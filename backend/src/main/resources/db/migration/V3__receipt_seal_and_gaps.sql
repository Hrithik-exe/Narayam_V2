-- V3: receipt sealing and pre-receipt schema gaps.
--
-- Sealing: inserting a receipt opens it (a row in receipt_open). Lines can be added only
-- while it is open. The open row carries a deferred foreign key that can never be met, so
-- COMMIT fails until the row is deleted, and deleting it checks the lines.
-- Needs PRAGMA foreign_keys = ON (set on the app's connection).

CREATE TABLE receipt_seal_guard (
    id INTEGER PRIMARY KEY          -- always empty
);

CREATE TRIGGER receipt_seal_guard_stays_empty BEFORE INSERT ON receipt_seal_guard
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_SEAL_GUARD');
END;

CREATE TABLE receipt_open (
    receipt_id INTEGER PRIMARY KEY REFERENCES receipts(id),
    guard_id   INTEGER NOT NULL DEFAULT -1
        REFERENCES receipt_seal_guard(id) DEFERRABLE INITIALLY DEFERRED
);

-- A receipt that has lines or is cancelled can never be reopened or have its row replaced.
CREATE TRIGGER receipt_open_no_reopen BEFORE INSERT ON receipt_open
WHEN EXISTS (SELECT 1 FROM receipt_open WHERE receipt_id = NEW.receipt_id)
    OR EXISTS (SELECT 1 FROM receipt_lines WHERE receipt_id = NEW.receipt_id)
    OR EXISTS (SELECT 1 FROM receipts WHERE id = NEW.receipt_id AND cancelled_at IS NOT NULL)
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_SEALED');
END;

CREATE TRIGGER receipt_open_no_update BEFORE UPDATE ON receipt_open
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_SEALED');
END;

CREATE TRIGGER receipt_open_needs_lines BEFORE DELETE ON receipt_open
WHEN (SELECT COUNT(*) FROM receipt_lines WHERE receipt_id = OLD.receipt_id) = 0
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_NO_LINES');
END;

-- The payment split is already checked against total_paise by a CHECK on receipts (V2).
CREATE TRIGGER receipt_open_total_matches BEFORE DELETE ON receipt_open
WHEN (SELECT SUM(amount_paise) FROM receipt_lines WHERE receipt_id = OLD.receipt_id)
    <> (SELECT total_paise FROM receipts WHERE id = OLD.receipt_id)
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_TOTAL_MISMATCH');
END;

CREATE TRIGGER receipts_open_on_insert AFTER INSERT ON receipts
BEGIN
    INSERT INTO receipt_open (receipt_id) VALUES (NEW.id);
END;

CREATE TRIGGER receipt_lines_only_while_open BEFORE INSERT ON receipt_lines
WHEN NOT EXISTS (SELECT 1 FROM receipt_open o JOIN receipts r ON r.id = o.receipt_id
    WHERE o.receipt_id = NEW.receipt_id AND r.cancelled_at IS NULL)
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_SEALED');
END;

-- Staff-marked acknowledgement of a reminder. It does not mean a message was sent.
ALTER TABLE booking_occurrences ADD COLUMN reminded_at TEXT;
ALTER TABLE booking_occurrences ADD COLUMN reminded_by INTEGER REFERENCES users(id)
    CHECK ((reminded_by IS NULL) = (reminded_at IS NULL));

ALTER TABLE settings ADD COLUMN printer_host TEXT;
ALTER TABLE settings ADD COLUMN printer_name TEXT;
ALTER TABLE settings ADD COLUMN printer_port INTEGER NOT NULL DEFAULT 9100
    CHECK (printer_port BETWEEN 1 AND 65535);

CREATE UNIQUE INDEX ux_closures_user_date ON shift_closures(user_id, business_date);
CREATE UNIQUE INDEX ux_occurrences_receipt ON booking_occurrences(receipt_id)
    WHERE receipt_id IS NOT NULL;
CREATE INDEX ix_receipts_user_date ON receipts(created_by, business_date);
