// Mirrors docs/API_CONTRACT.md. Ids are integers, money fields (...Paise) are whole paise,
// dates are IST yyyy-MM-dd, instants are ISO-8601 UTC, times are HH:mm (IST).

export interface Paged<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
}

export type ErrorCode =
  | 'VALIDATION_FAILED'
  | 'BAD_REQUEST'
  | 'AMOUNT_MISMATCH'
  | 'NAKSHATRA_REQUIRED'
  | 'IMPORT_INVALID'
  | 'CHECKSUM_MISMATCH'
  | 'INTEGRITY_CHECK_FAILED'
  | 'UNAUTHENTICATED'
  | 'INVALID_CREDENTIALS'
  | 'FORBIDDEN'
  | 'CSRF_INVALID'
  | 'NOT_FOUND'
  | 'METHOD_NOT_ALLOWED'
  | 'CONFLICT'
  | 'ALREADY_INITIALIZED'
  | 'USERNAME_TAKEN'
  | 'LAST_ADMIN'
  | 'INACTIVE_ITEM'
  | 'QUOTA_EXCEEDED'
  | 'IDEMPOTENCY_KEY_REUSED'
  | 'ALREADY_CANCELLED'
  | 'ALREADY_CONVERTED'
  | 'CLOSURE_EXISTS'
  | 'INTERNAL_ERROR'
  | 'BACKUP_FAILED';

export interface FieldError {
  field: string;
  code: string;
}

export interface ProblemDetail {
  type: string;
  title: string;
  status: number;
  instance: string;
  code: string;
  fields?: FieldError[];
  params?: Record<string, unknown>;
}

// Setup and auth

export type Role = 'ADMIN' | 'COUNTER_STAFF' | 'AUDITOR';

export interface SetupStatus {
  initialized: boolean;
}

export interface SetupRequest {
  templeNameEn: string;
  templeNameMl: string;
  addressEn?: string | null;
  addressMl?: string | null;
  phone?: string | null;
  adminUsername: string;
  adminDisplayName: string;
  adminPassword: string;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface Me {
  id: number;
  username: string;
  displayName: string;
  role: Role;
  csrfToken: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

// Settings, users, audit

export type PrintMode = 'THERMAL_58' | 'THERMAL_80' | 'A5' | 'A4' | 'PREPRINTED';

export interface Settings {
  templeNameEn: string;
  templeNameMl: string;
  addressEn?: string | null;
  addressMl?: string | null;
  phone?: string | null;
  hasLogo: boolean;
  receiptPrefix: string;
  fyStartMonth: number;
  upiId?: string | null;
  upiPayeeName?: string | null;
  printMode: PrintMode;
  allowStaffCalendarEntry: boolean;
  backupSecondaryDir?: string | null;
  autoBackupOnExit: boolean;
  printerHost?: string | null;
  printerName?: string | null;
  /** 1-65535. */
  printerPort: number;
  version: number;
}

/** An omitted `printerPort` means 9100. */
export type SettingsUpdate = Omit<Settings, 'hasLogo' | 'printerPort'> & { printerPort?: number };

/** GET /api/public/branding (no login; 404 before setup). */
export interface Branding {
  templeNameEn: string;
  templeNameMl: string;
  hasLogo: boolean;
}

export interface User {
  id: number;
  username: string;
  displayName: string;
  role: Role;
  active: boolean;
  version: number;
}

export interface CreateUserRequest {
  username: string;
  displayName: string;
  role: Role;
  password: string;
}

export interface UpdateUserRequest {
  displayName: string;
  role: Role;
  active: boolean;
  version: number;
}

export interface ResetPasswordRequest {
  newPassword: string;
}

export type AuditAction =
  | 'CREATE'
  | 'UPDATE'
  | 'DEACTIVATE'
  | 'DELETE'
  | 'CANCEL'
  | 'PRINT'
  | 'SETUP'
  | 'LOGIN'
  | 'LOGOUT'
  | 'PASSWORD_CHANGE'
  | 'PASSWORD_RESET'
  | 'IMPORT'
  | 'BACKUP'
  | 'RESTORE';

export type AuditEntityType =
  | 'USER'
  | 'SETTINGS'
  | 'DEITY'
  | 'CATEGORY'
  | 'POOJA'
  | 'CALENDAR_ENTRY'
  | 'RECEIPT'
  | 'BOOKING'
  | 'OCCURRENCE'
  | 'CLOSURE'
  | 'BACKUP';

/** Query of GET /api/audit. A type alias, so it can be passed as `request`'s `query`. */
export type AuditQuery = {
  from?: string;
  to?: string;
  userId?: number;
  action?: AuditAction;
  entityType?: AuditEntityType;
  page?: number;
  size?: number;
};

export interface AuditEntry {
  id: number;
  occurredAt: string;
  username: string;
  role: string;
  action: AuditAction;
  entityType: AuditEntityType;
  entityId?: string | null;
  beforeJson?: string | null;
  afterJson?: string | null;
  reason?: string | null;
}

// Catalog

export interface Deity {
  id: number;
  nameEn: string;
  nameMl: string;
  sortOrder: number;
  active: boolean;
  version: number;
}

export type Category = Deity;

export interface Pooja {
  id: number;
  deityId?: number | null;
  categoryId?: number | null;
  nameEn: string;
  nameMl: string;
  /** Comma-separated. */
  phoneticAliases?: string | null;
  pricePaise: number;
  variableAmount: boolean;
  requiresNakshatra: boolean;
  maxDailyQuota?: number | null;
  printToken: boolean;
  active: boolean;
  version: number;
}

/** POST body. PUT takes the same fields plus `version`. */
export type NewItem<T extends { id: number; version: number }> = Omit<T, 'id' | 'version'>;
export type ItemUpdate<T extends { id: number; version: number }> = Omit<T, 'id'>;

// Calendar

export interface CalendarEntry {
  date: string;
  mapped: boolean;
  kollamYear?: number | null;
  kollamMonth?: number | null;
  kollamDay?: number | null;
  star1Id?: number | null;
  star1EndTime?: string | null;
  star2Id?: number | null;
  star2EndTime?: string | null;
  tithiEn?: string | null;
  tithiMl?: string | null;
  festivalEn?: string | null;
  festivalMl?: string | null;
  version?: number | null;
}

/** Item of /api/calendar/nakshatras and /api/calendar/months. */
export interface CalendarName {
  id: number;
  nameMl: string;
  nameEn: string;
}

export interface CalendarBulkRequest {
  entries: CalendarEntry[];
}

export interface CalendarBulkResult {
  saved: number;
}

export interface CalendarImportResult {
  dryRun: boolean;
  valid: number;
  invalid: number;
  errors: { row: number; field: string; code: string }[];
}

// Receipts

export type LineType = 'POOJA' | 'DONATION';
export type PaymentMode = 'CASH' | 'UPI' | 'CARD' | 'BANK' | 'SPLIT';

export interface NewReceiptLine {
  type: LineType;
  poojaId?: number | null;
  quantity: number;
  /** Only for donations and variable-amount poojas. */
  unitPricePaise?: number | null;
  devoteeName?: string | null;
  nakshatraId?: number | null;
  poojaDate: string;
}

export interface NewPayment {
  mode: PaymentMode;
  cashPaise: number;
  upiPaise: number;
  cardPaise: number;
  bankPaise: number;
  tenderedPaise: number;
  utr?: string | null;
}

export interface NewReceipt {
  devoteeName?: string | null;
  phone?: string | null;
  nakshatraId?: number | null;
  lines: NewReceiptLine[];
  payment: NewPayment;
  occurrenceId?: number | null;
}

export interface Payment extends NewPayment {
  changePaise: number;
}

export interface ReceiptLine {
  lineNo: number;
  type: LineType;
  poojaId?: number | null;
  nameEn: string;
  nameMl: string;
  unitPricePaise: number;
  quantity: number;
  amountPaise: number;
  devoteeName?: string | null;
  nakshatraId?: number | null;
  poojaDate: string;
}

export interface Receipt {
  id: number;
  receiptNo: string;
  businessDate: string;
  createdAt: string;
  createdBy: number;
  devoteeName?: string | null;
  phone?: string | null;
  nakshatraId?: number | null;
  totalPaise: number;
  payment: Payment;
  lines: ReceiptLine[];
  printCount: number;
  cancelledAt?: string | null;
  cancelReason?: string | null;
}

export interface CancelReceiptRequest {
  reason: string;
}

export interface PrintResult {
  printCount: number;
  duplicate: boolean;
}

export interface DevoteeSuggestion {
  devoteeName: string;
  phone: string;
  nakshatraId?: number | null;
}

// Bookings and reminders

export type Recurrence =
  | 'ONCE'
  | 'MONTHLY_NAKSHATRA'
  | 'MONTHLY_GREGORIAN'
  | 'ANNUAL_KOLLAM'
  | 'ANNUAL_GREGORIAN';

export interface Booking {
  id: number;
  devoteeName: string;
  phone?: string | null;
  poojaId: number;
  quantity: number;
  nakshatraId?: number | null;
  recurrence: Recurrence;
  startDate: string;
  endDate?: string | null;
  gregorianMonth?: number | null;
  gregorianDay?: number | null;
  kollamMonth?: number | null;
  kollamDay?: number | null;
  notes?: string | null;
  active: boolean;
  version: number;
}

export type OccurrenceSource = 'CALENDAR' | 'RULE' | 'MANUAL';
export type OccurrenceStatus = 'PENDING' | 'CONVERTED' | 'SKIPPED';

export interface Occurrence {
  id: number;
  bookingId: number;
  dueDate: string;
  source: OccurrenceSource;
  status: OccurrenceStatus;
  receiptId?: number | null;
  /** Staff acknowledged the reminder. It never means a message was sent. */
  remindedAt?: string | null;
  remindedBy?: number | null;
  version: number;
  booking: Booking;
}

export interface ManualOccurrenceRequest {
  dueDate: string;
}

export type ReminderWindow = 'TODAY' | 'DAYS_3' | 'DAYS_7' | 'OVERDUE';

export interface SkipOccurrenceRequest {
  version: number;
}

export interface MarkRemindedRequest {
  version: number;
}

export interface ReminderWarning {
  bookingId: number;
  unmappedHorizonReached: boolean;
  nextDayMissing: boolean;
}

/** GET /api/reminders. A booking with no date yet can still warn. */
export interface RemindersResponse {
  items: Occurrence[];
  warnings: ReminderWarning[];
}

export interface PriestSheetRow {
  poojaNameEn: string;
  poojaNameMl: string;
  devoteeName: string;
  nakshatraId?: number | null;
  quantity: number;
  receiptNo?: string | null;
}

// Closures, reports, backups

export interface ClosurePreview {
  businessDate: string;
  cashReceiptsPaise: number;
}

export interface NewClosure {
  businessDate: string;
  openingCashPaise: number;
  countedCashPaise: number;
  notes?: string | null;
}

export interface Closure extends NewClosure {
  id: number;
  expectedCashPaise: number;
  variancePaise: number;
  closedAt: string;
  userId: number;
  userDisplayName: string;
}

export interface ReportSummary {
  totalPaise: number;
  receiptCount: number;
  cancelledCount: number;
  byMode: { mode: PaymentMode; amountPaise: number }[];
  byDay: { date: string; amountPaise: number }[];
  topPoojas: { poojaId: number; nameEn: string; nameMl: string; quantity: number; amountPaise: number }[];
  donationPaise: number;
}

export type BackupTrigger = 'MANUAL' | 'SCHEDULED' | 'EXIT' | 'PRE_RESTORE';
export type BackupResult = 'SUCCESS' | 'FAILED';

/** GET /api/backups/status (any role; no file details). */
export interface BackupStatus {
  lastStatus?: BackupResult | null;
  lastSuccessAt?: string | null;
  lastFailureAt?: string | null;
}

export interface Backup {
  id: number;
  createdAt: string;
  triggerType: BackupTrigger;
  status: BackupResult;
  fileName?: string | null;
  sha256?: string | null;
  sizeBytes?: number | null;
  mirrored: boolean;
  errorCode?: string | null;
}

export interface RestoreRequest {
  adminPassword: string;
}

export interface RestoreResult {
  restartRequired: boolean;
}
