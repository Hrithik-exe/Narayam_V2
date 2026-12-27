-- Core schema. Never edit after it has been applied; add a new migration.
-- Type rules (Hibernate validate): INTEGER=Integer, BIGINT=Long, BOOLEAN=Boolean, TEXT=String.
-- Timestamps are ISO-8601 UTC text; business dates are IST yyyy-MM-dd text.
-- No users or settings rows are seeded: an empty users table starts the Setup Wizard.

CREATE TABLE users (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    username      TEXT    NOT NULL UNIQUE COLLATE NOCASE,
    password_hash TEXT    NOT NULL,
    display_name  TEXT    NOT NULL,
    role          TEXT    NOT NULL CHECK (role IN ('ADMIN','COUNTER_STAFF','AUDITOR')),
    active        BOOLEAN NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    created_at    TEXT    NOT NULL,
    updated_at    TEXT    NOT NULL,
    version       INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE sessions (
    token_hash   TEXT    PRIMARY KEY,               -- SHA-256 hex of the opaque token
    user_id      INTEGER NOT NULL REFERENCES users(id),
    csrf_token   TEXT    NOT NULL,
    created_at   TEXT    NOT NULL,
    last_seen_at TEXT    NOT NULL,
    expires_at   TEXT    NOT NULL
);
CREATE INDEX ix_sessions_user ON sessions(user_id);

CREATE TABLE settings (
    id                         INTEGER PRIMARY KEY CHECK (id = 1),
    temple_name_en             TEXT    NOT NULL,
    temple_name_ml             TEXT    NOT NULL,
    address_en                 TEXT,
    address_ml                 TEXT,
    phone                      TEXT,
    logo                       BLOB,
    logo_content_type          TEXT,
    receipt_prefix             TEXT    NOT NULL DEFAULT 'NR',
    fy_start_month             INTEGER NOT NULL DEFAULT 4 CHECK (fy_start_month BETWEEN 1 AND 12),
    upi_id                     TEXT,
    upi_payee_name             TEXT,
    print_mode                 TEXT    NOT NULL DEFAULT 'A5'
        CHECK (print_mode IN ('THERMAL_58','THERMAL_80','A5','A4','PREPRINTED')),
    allow_staff_calendar_entry BOOLEAN NOT NULL DEFAULT 0 CHECK (allow_staff_calendar_entry IN (0,1)),
    backup_secondary_dir       TEXT,
    auto_backup_on_exit        BOOLEAN NOT NULL DEFAULT 0 CHECK (auto_backup_on_exit IN (0,1)),
    updated_at                 TEXT    NOT NULL,
    version                    INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE audit_logs (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    occurred_at TEXT    NOT NULL,
    user_id     INTEGER REFERENCES users(id),
    username    TEXT    NOT NULL,
    role        TEXT    NOT NULL,
    action      TEXT    NOT NULL,
    entity_type TEXT    NOT NULL,
    entity_id   TEXT,
    before_json TEXT,
    after_json  TEXT,
    reason      TEXT
);
CREATE INDEX ix_audit_time ON audit_logs(occurred_at);
CREATE INDEX ix_audit_entity ON audit_logs(entity_type, entity_id);

CREATE TRIGGER audit_logs_no_update BEFORE UPDATE ON audit_logs
BEGIN
    SELECT RAISE(ABORT, 'AUDIT_APPEND_ONLY');
END;

CREATE TRIGGER audit_logs_no_delete BEFORE DELETE ON audit_logs
BEGIN
    SELECT RAISE(ABORT, 'AUDIT_APPEND_ONLY');
END;

-- INSERT OR REPLACE would otherwise overwrite a row without firing the delete trigger.
CREATE TRIGGER audit_logs_no_replace BEFORE INSERT ON audit_logs
WHEN EXISTS (SELECT 1 FROM audit_logs WHERE id = NEW.id)
BEGIN
    SELECT RAISE(ABORT, 'AUDIT_APPEND_ONLY');
END;
