package com.narayam.common;

import org.springframework.http.HttpStatus;

/** Stable codes the UI translates. Add feature codes here (Account 1). */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    BAD_REQUEST(HttpStatus.BAD_REQUEST),
    AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST),
    NAKSHATRA_REQUIRED(HttpStatus.BAD_REQUEST),
    IMPORT_INVALID(HttpStatus.BAD_REQUEST),
    CHECKSUM_MISMATCH(HttpStatus.BAD_REQUEST),
    INTEGRITY_CHECK_FAILED(HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    CSRF_INVALID(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    CONFLICT(HttpStatus.CONFLICT),
    ALREADY_INITIALIZED(HttpStatus.CONFLICT),
    USERNAME_TAKEN(HttpStatus.CONFLICT),
    LAST_ADMIN(HttpStatus.CONFLICT),
    INACTIVE_ITEM(HttpStatus.CONFLICT),
    QUOTA_EXCEEDED(HttpStatus.CONFLICT),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT),
    ALREADY_CANCELLED(HttpStatus.CONFLICT),
    ALREADY_CONVERTED(HttpStatus.CONFLICT),
    CLOSURE_EXISTS(HttpStatus.CONFLICT),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR),
    BACKUP_FAILED(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
