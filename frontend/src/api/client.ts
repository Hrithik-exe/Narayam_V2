import type { FieldError, Me, ProblemDetail } from '../types/api';

export type ApiErrorKind = 'problem' | 'network' | 'invalid-response';

export class ApiError extends Error {
  readonly kind: ApiErrorKind;
  /** HTTP status, or 0 when no response arrived. */
  readonly status: number;
  /** Translate with the `errors.*` i18n keys. */
  readonly code: string;
  readonly fields: FieldError[];
  readonly params: Record<string, unknown>;

  constructor(
    kind: ApiErrorKind,
    status: number,
    code: string,
    fields: FieldError[] = [],
    params: Record<string, unknown> = {},
    cause?: unknown,
  ) {
    super(`${code} (HTTP ${status})`, { cause });
    this.name = 'ApiError';
    this.kind = kind;
    this.status = status;
    this.code = code;
    this.fields = fields;
    this.params = params;
  }
}

export type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface RequestOptions {
  method?: Method;
  /** Plain values are sent as JSON; FormData and Blob are sent unchanged. */
  body?: unknown;
  query?: Record<string, string | number | boolean | null | undefined>;
  /** Reuse the same key when retrying the same receipt. */
  idempotencyKey?: string;
  signal?: AbortSignal;
}

// Login and setup are the only writes without a CSRF token; both require JSON.
const CSRF_EXEMPT = new Set(['/auth/login', '/setup']);
// Responses of these paths are `Me`, which carries the current token.
const ME_PATHS = new Set(['/auth/login', '/setup', '/auth/me']);

let csrfToken: string | null = null;
let refreshing: Promise<unknown> | null = null;

export function setCsrfToken(token: string | null): void {
  csrfToken = token;
}

/** After a page reload the token is gone from memory, so fetch it again through /auth/me. */
async function refreshCsrfToken(): Promise<void> {
  refreshing ??= request<Me>('/auth/me').finally(() => {
    refreshing = null;
  });
  await refreshing;
}

function buildUrl(path: string, query: RequestOptions['query']): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value));
    }
  }
  const suffix = search.toString();
  return `/api${path}${suffix ? `?${suffix}` : ''}`;
}

function isAbort(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError';
}

async function toApiError(response: Response): Promise<ApiError> {
  let cause: unknown;
  try {
    const problem = (await response.json()) as Partial<ProblemDetail> | null;
    if (typeof problem?.code === 'string') {
      return new ApiError('problem', response.status, problem.code, problem.fields, problem.params);
    }
  } catch (error) {
    cause = error;
  }
  return new ApiError('invalid-response', response.status, 'INVALID_RESPONSE', [], {}, cause);
}

async function send(path: string, options: RequestOptions): Promise<Response> {
  const method = options.method ?? 'GET';
  const needsCsrf = method !== 'GET' && !CSRF_EXEMPT.has(path);
  if (needsCsrf && csrfToken === null) {
    await refreshCsrfToken();
  }

  const headers = new Headers({ Accept: 'application/json, application/problem+json, */*' });
  let body: BodyInit | undefined;
  if (options.body instanceof FormData || options.body instanceof Blob) {
    body = options.body;
  } else if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json');
    body = JSON.stringify(options.body);
  } else if (CSRF_EXEMPT.has(path)) {
    headers.set('Content-Type', 'application/json');
  }
  if (needsCsrf && csrfToken !== null) {
    headers.set('X-CSRF-Token', csrfToken);
  }
  if (options.idempotencyKey) {
    headers.set('Idempotency-Key', options.idempotencyKey);
  }

  let response: Response;
  try {
    response = await fetch(buildUrl(path, options.query), {
      method,
      headers,
      body,
      credentials: 'include',
      signal: options.signal,
    });
  } catch (error) {
    if (isAbort(error)) {
      throw error;
    }
    throw new ApiError('network', 0, 'NETWORK_ERROR', [], {}, error);
  }

  if (!response.ok) {
    const failure = await toApiError(response);
    if (failure.status === 401) {
      csrfToken = null;
    }
    throw failure;
  }
  return response;
}

/** A rejected token means the write did not run, so refresh it and try exactly once more. */
async function sendWithCsrfRetry(path: string, options: RequestOptions): Promise<Response> {
  try {
    return await send(path, options);
  } catch (error) {
    if (!(error instanceof ApiError) || error.code !== 'CSRF_INVALID') {
      throw error;
    }
    csrfToken = null;
    await refreshCsrfToken();
    return send(path, options);
  }
}

/**
 * JSON call to `/api{path}`. Use `request<void>` for 204 endpoints.
 * Throws ApiError on every failure (AbortError if the caller cancelled).
 */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const response = await sendWithCsrfRetry(path, options);
  if (path === '/auth/logout') {
    csrfToken = null;
  }
  if (response.status === 204) {
    return undefined as T;
  }
  let data: unknown;
  try {
    data = await response.json();
  } catch (error) {
    if (isAbort(error)) {
      throw error;
    }
    // Empty or non-JSON success reply: never pretend it worked.
    throw new ApiError('invalid-response', response.status, 'INVALID_RESPONSE', [], {}, error);
  }
  if (ME_PATHS.has(path)) {
    csrfToken = (data as Me).csrfToken;
  }
  return data as T;
}

/** For files: logo, calendar template, report spreadsheets. */
export async function requestBlob(path: string, options: RequestOptions = {}): Promise<Blob> {
  const response = await sendWithCsrfRetry(path, options);
  try {
    return await response.blob();
  } catch (error) {
    if (isAbort(error)) {
      throw error;
    }
    throw new ApiError('network', response.status, 'NETWORK_ERROR', [], {}, error);
  }
}
