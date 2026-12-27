-- Domain schema: catalog, manual calendar, receipts, bookings, closures, backups.
-- Money is integer paise (BIGINT has INTEGER affinity); fractions are rejected.

CREATE TABLE deities (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name_en    TEXT    NOT NULL,
    name_ml    TEXT    NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    active     BOOLEAN NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    version    INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE categories (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name_en    TEXT    NOT NULL,
    name_ml    TEXT    NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    active     BOOLEAN NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    version    INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE poojas (
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    deity_id          INTEGER REFERENCES deities(id),
    category_id       INTEGER REFERENCES categories(id),
    name_en           TEXT    NOT NULL,
    name_ml           TEXT    NOT NULL,
    phonetic_aliases  TEXT,
    price_paise            BIGINT  NOT NULL CHECK (typeof(price_paise) = 'integer' AND price_paise >= 0),
    variable_amount   BOOLEAN NOT NULL DEFAULT 0 CHECK (variable_amount IN (0,1)),
    requires_nakshatra BOOLEAN NOT NULL DEFAULT 0 CHECK (requires_nakshatra IN (0,1)),
    max_daily_quota   INTEGER CHECK (max_daily_quota > 0),
    print_token       BOOLEAN NOT NULL DEFAULT 0 CHECK (print_token IN (0,1)),
    active            BOOLEAN NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    version           INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE nakshatras (
    id      INTEGER PRIMARY KEY CHECK (id BETWEEN 1 AND 27),
    name_ml TEXT NOT NULL,
    name_en TEXT NOT NULL
);
INSERT INTO nakshatras (id, name_ml, name_en) VALUES
    (1, 'അശ്വതി', 'Ashwathi'),
    (2, 'ഭരണി', 'Bharani'),
    (3, 'കാർത്തിക', 'Karthika'),
    (4, 'രോഹിണി', 'Rohini'),
    (5, 'മകയിരം', 'Makayiram'),
    (6, 'തിരുവാതിര', 'Thiruvathira'),
    (7, 'പുണർതം', 'Punartham'),
    (8, 'പൂയം', 'Pooyam'),
    (9, 'ആയില്യം', 'Ayilyam'),
    (10, 'മകം', 'Makam'),
    (11, 'പൂരം', 'Pooram'),
    (12, 'ഉത്രം', 'Uthram'),
    (13, 'അത്തം', 'Atham'),
    (14, 'ചിത്തിര', 'Chithira'),
    (15, 'ചോതി', 'Chothi'),
    (16, 'വിശാഖം', 'Vishakham'),
    (17, 'അനിഴം', 'Anizham'),
    (18, 'തൃക്കേട്ട', 'Thrikketta'),
    (19, 'മൂലം', 'Moolam'),
    (20, 'പൂരാടം', 'Pooradam'),
    (21, 'ഉത്രാടം', 'Uthradam'),
    (22, 'തിരുവോണം', 'Thiruvonam'),
    (23, 'അവിട്ടം', 'Avittam'),
    (24, 'ചതയം', 'Chathayam'),
    (25, 'പൂരുരുട്ടാതി', 'Pooruruttathi'),
    (26, 'ഉത്രട്ടാതി', 'Uthrattathi'),
    (27, 'രേവതി', 'Revathi');

CREATE TABLE kollavarsham_months (
    id      INTEGER PRIMARY KEY CHECK (id BETWEEN 1 AND 12),
    name_ml TEXT NOT NULL,
    name_en TEXT NOT NULL
);
INSERT INTO kollavarsham_months (id, name_ml, name_en) VALUES
    (1, 'ചിങ്ങം', 'Chingam'),
    (2, 'കന്നി', 'Kanni'),
    (3, 'തുലാം', 'Thulam'),
    (4, 'വൃശ്ചികം', 'Vrischikam'),
    (5, 'ധനു', 'Dhanu'),
    (6, 'മകരം', 'Makaram'),
    (7, 'കുംഭം', 'Kumbham'),
    (8, 'മീനം', 'Meenam'),
    (9, 'മേടം', 'Medam'),
    (10, 'ഇടവം', 'Edavam'),
    (11, 'മിഥുനം', 'Mithunam'),
    (12, 'കർക്കടകം', 'Karkidakam');

-- 100% user-entered. A missing date is simply unmapped.
CREATE TABLE calendar_entries (
    gregorian_date TEXT    PRIMARY KEY NOT NULL CHECK (date(gregorian_date) IS gregorian_date),
    kollam_year    INTEGER,
    kollam_month   INTEGER REFERENCES kollavarsham_months(id),
    kollam_day     INTEGER CHECK (kollam_day BETWEEN 1 AND 32),
    star1_id       INTEGER REFERENCES nakshatras(id),
    star1_end_time TEXT,
    star2_id       INTEGER REFERENCES nakshatras(id),
    star2_end_time TEXT,
    tithi_en       TEXT,
    tithi_ml       TEXT,
    festival_en    TEXT,
    festival_ml    TEXT,
    updated_at     TEXT    NOT NULL,
    updated_by     INTEGER NOT NULL REFERENCES users(id),
    version        INTEGER NOT NULL DEFAULT 0
);

-- Allocate inside the receipt transaction with one upsert ... RETURNING last_no.
CREATE TABLE receipt_sequences (
    series  TEXT   NOT NULL,
    fy      TEXT   NOT NULL,
    last_no BIGINT NOT NULL CHECK (last_no > 0),
    PRIMARY KEY (series, fy)
);

CREATE TABLE receipts (
    id                     INTEGER PRIMARY KEY AUTOINCREMENT,
    receipt_no             TEXT    NOT NULL UNIQUE,
    series                 TEXT    NOT NULL,
    fy                     TEXT    NOT NULL,
    seq_no                 BIGINT  NOT NULL,
    idempotency_key        TEXT    NOT NULL UNIQUE,
    request_hash           TEXT    NOT NULL,
    business_date          TEXT NOT NULL CHECK (date(business_date) IS business_date),
    created_at             TEXT    NOT NULL,
    created_by             INTEGER NOT NULL REFERENCES users(id),
    devotee_name           TEXT,
    phone                  TEXT,
    nakshatra_id           INTEGER REFERENCES nakshatras(id),
    total_paise            BIGINT  NOT NULL CHECK (typeof(total_paise) = 'integer' AND total_paise > 0),
    payment_mode           TEXT    NOT NULL CHECK (payment_mode IN ('CASH','UPI','CARD','BANK','SPLIT')),
    cash_paise             BIGINT  NOT NULL CHECK (typeof(cash_paise) = 'integer' AND cash_paise >= 0),
    upi_paise              BIGINT  NOT NULL CHECK (typeof(upi_paise) = 'integer' AND upi_paise >= 0),
    card_paise             BIGINT  NOT NULL CHECK (typeof(card_paise) = 'integer' AND card_paise >= 0),
    bank_paise             BIGINT  NOT NULL CHECK (typeof(bank_paise) = 'integer' AND bank_paise >= 0),
    tendered_paise         BIGINT  NOT NULL CHECK (typeof(tendered_paise) = 'integer' AND tendered_paise >= 0),
    change_paise           BIGINT  NOT NULL CHECK (typeof(change_paise) = 'integer' AND change_paise >= 0),
    utr                    TEXT,
    print_count            INTEGER NOT NULL DEFAULT 0 CHECK (print_count >= 0),
    cancelled_at           TEXT,
    cancelled_by           INTEGER REFERENCES users(id),
    cancel_reason          TEXT,
    version                INTEGER NOT NULL DEFAULT 0,
    UNIQUE (series, fy, seq_no),
    CHECK (cash_paise + upi_paise + card_paise + bank_paise = total_paise),
    CHECK (payment_mode <> 'CASH' OR cash_paise = total_paise),
    CHECK (payment_mode <> 'UPI'  OR upi_paise  = total_paise),
    CHECK (payment_mode <> 'CARD' OR card_paise = total_paise),
    CHECK (payment_mode <> 'BANK' OR bank_paise = total_paise),
    CHECK ((cancelled_at IS NULL AND cancelled_by IS NULL AND cancel_reason IS NULL)
        OR (cancelled_at IS NOT NULL AND cancelled_by IS NOT NULL AND length(trim(cancel_reason)) > 0))
);
CREATE INDEX ix_receipts_date ON receipts(business_date);
CREATE INDEX ix_receipts_phone ON receipts(phone);

CREATE TABLE receipt_lines (
    id                     INTEGER PRIMARY KEY AUTOINCREMENT,
    receipt_id             INTEGER NOT NULL REFERENCES receipts(id),
    line_no                INTEGER NOT NULL,
    line_type              TEXT    NOT NULL CHECK (line_type IN ('POOJA','DONATION')),
    pooja_id               INTEGER REFERENCES poojas(id),
    name_en                TEXT    NOT NULL,
    name_ml                TEXT    NOT NULL,
    unit_price_paise       BIGINT  NOT NULL CHECK (typeof(unit_price_paise) = 'integer' AND unit_price_paise > 0),
    quantity               INTEGER NOT NULL CHECK (quantity > 0),
    amount_paise           BIGINT  NOT NULL CHECK (typeof(amount_paise) = 'integer' AND amount_paise > 0),
    devotee_name           TEXT,
    nakshatra_id           INTEGER REFERENCES nakshatras(id),
    pooja_date             TEXT NOT NULL CHECK (date(pooja_date) IS pooja_date),
    UNIQUE (receipt_id, line_no),
    CHECK (amount_paise = unit_price_paise * quantity),
    CHECK (line_type <> 'POOJA' OR pooja_id IS NOT NULL),
    CHECK (line_type <> 'DONATION' OR (pooja_id IS NULL AND name_ml = 'സംഭാവന'))
);
CREATE INDEX ix_lines_pooja_date ON receipt_lines(pooja_date, pooja_id);

CREATE TRIGGER receipts_no_delete BEFORE DELETE ON receipts
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_IMMUTABLE');
END;

CREATE TRIGGER receipts_no_replace BEFORE INSERT ON receipts
WHEN EXISTS (SELECT 1 FROM receipts WHERE id = NEW.id OR receipt_no = NEW.receipt_no
    OR idempotency_key = NEW.idempotency_key OR (series = NEW.series AND fy = NEW.fy AND seq_no = NEW.seq_no))
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_DUPLICATE');
END;

-- Only print_count, version and a one-time cancellation may change.
CREATE TRIGGER receipts_frozen BEFORE UPDATE ON receipts
WHEN NEW.id IS NOT OLD.id OR NEW.receipt_no IS NOT OLD.receipt_no OR NEW.series IS NOT OLD.series OR NEW.fy IS NOT OLD.fy OR NEW.seq_no IS NOT OLD.seq_no OR NEW.idempotency_key IS NOT OLD.idempotency_key OR NEW.request_hash IS NOT OLD.request_hash OR NEW.business_date IS NOT OLD.business_date OR NEW.created_at IS NOT OLD.created_at OR NEW.created_by IS NOT OLD.created_by OR NEW.devotee_name IS NOT OLD.devotee_name OR NEW.phone IS NOT OLD.phone OR NEW.nakshatra_id IS NOT OLD.nakshatra_id OR NEW.total_paise IS NOT OLD.total_paise OR NEW.payment_mode IS NOT OLD.payment_mode OR NEW.cash_paise IS NOT OLD.cash_paise OR NEW.upi_paise IS NOT OLD.upi_paise OR NEW.card_paise IS NOT OLD.card_paise OR NEW.bank_paise IS NOT OLD.bank_paise OR NEW.tendered_paise IS NOT OLD.tendered_paise OR NEW.change_paise IS NOT OLD.change_paise OR NEW.utr IS NOT OLD.utr
    OR NEW.print_count < OLD.print_count
    OR (OLD.cancelled_at IS NOT NULL AND (NEW.cancelled_at IS NOT OLD.cancelled_at OR NEW.cancelled_by IS NOT OLD.cancelled_by OR NEW.cancel_reason IS NOT OLD.cancel_reason))
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_IMMUTABLE');
END;

CREATE TRIGGER receipt_lines_no_update BEFORE UPDATE ON receipt_lines
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_IMMUTABLE');
END;

CREATE TRIGGER receipt_lines_no_delete BEFORE DELETE ON receipt_lines
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_IMMUTABLE');
END;

CREATE TRIGGER receipt_lines_no_replace BEFORE INSERT ON receipt_lines
WHEN EXISTS (SELECT 1 FROM receipt_lines WHERE id = NEW.id OR (receipt_id = NEW.receipt_id AND line_no = NEW.line_no))
BEGIN
    SELECT RAISE(ABORT, 'RECEIPT_IMMUTABLE');
END;

CREATE TABLE bookings (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    devotee_name    TEXT    NOT NULL,
    phone           TEXT,
    pooja_id        INTEGER NOT NULL REFERENCES poojas(id),
    quantity        INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
    nakshatra_id    INTEGER REFERENCES nakshatras(id),
    recurrence      TEXT    NOT NULL CHECK (recurrence IN
        ('ONCE','MONTHLY_NAKSHATRA','MONTHLY_GREGORIAN','ANNUAL_KOLLAM','ANNUAL_GREGORIAN')),
    start_date      TEXT NOT NULL CHECK (date(start_date) IS start_date),
    end_date        TEXT CHECK (date(end_date) IS end_date),
    gregorian_month INTEGER CHECK (gregorian_month BETWEEN 1 AND 12),
    gregorian_day   INTEGER CHECK (gregorian_day BETWEEN 1 AND 31),
    kollam_month    INTEGER REFERENCES kollavarsham_months(id),
    kollam_day      INTEGER CHECK (kollam_day BETWEEN 1 AND 32),
    notes           TEXT,
    active          BOOLEAN NOT NULL DEFAULT 1 CHECK (active IN (0,1)),
    created_at      TEXT    NOT NULL,
    created_by      INTEGER NOT NULL REFERENCES users(id),
    version         INTEGER NOT NULL DEFAULT 0,
    CHECK (recurrence <> 'MONTHLY_NAKSHATRA' OR nakshatra_id IS NOT NULL),
    CHECK (recurrence <> 'MONTHLY_GREGORIAN' OR gregorian_day IS NOT NULL),
    CHECK (recurrence <> 'ANNUAL_GREGORIAN' OR (gregorian_month IS NOT NULL AND gregorian_day IS NOT NULL)),
    CHECK (recurrence <> 'ANNUAL_KOLLAM' OR (kollam_month IS NOT NULL
        AND (kollam_day IS NOT NULL OR nakshatra_id IS NOT NULL)))
);

-- One row per due date; receipt_id is set by convert-to-receipt.
CREATE TABLE booking_occurrences (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    booking_id INTEGER NOT NULL REFERENCES bookings(id),
    due_date   TEXT NOT NULL CHECK (date(due_date) IS due_date),
    source     TEXT    NOT NULL CHECK (source IN ('CALENDAR','RULE','MANUAL')),
    status     TEXT    NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','CONVERTED','SKIPPED')),
    receipt_id INTEGER REFERENCES receipts(id),
    version    INTEGER NOT NULL DEFAULT 0,
    UNIQUE (booking_id, due_date),
    CHECK ((status = 'CONVERTED') = (receipt_id IS NOT NULL))
);
CREATE INDEX ix_occurrences_due ON booking_occurrences(status, due_date);

CREATE TABLE shift_closures (
    id                     INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id                INTEGER NOT NULL REFERENCES users(id),
    business_date          TEXT NOT NULL CHECK (date(business_date) IS business_date),
    closed_at              TEXT    NOT NULL,
    opening_cash_paise     BIGINT  NOT NULL CHECK (typeof(opening_cash_paise) = 'integer' AND opening_cash_paise >= 0),
    expected_cash_paise    BIGINT  NOT NULL CHECK (typeof(expected_cash_paise) = 'integer' AND expected_cash_paise >= 0),
    counted_cash_paise     BIGINT  NOT NULL CHECK (typeof(counted_cash_paise) = 'integer' AND counted_cash_paise >= 0),
    variance_paise         BIGINT  NOT NULL CHECK (typeof(variance_paise) = 'integer'),
    notes                  TEXT,
    CHECK (variance_paise = counted_cash_paise - expected_cash_paise)
);
CREATE INDEX ix_closures_date ON shift_closures(business_date);

CREATE TABLE backups (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at   TEXT    NOT NULL,
    created_by   INTEGER REFERENCES users(id),
    trigger_type TEXT    NOT NULL CHECK (trigger_type IN ('MANUAL','SCHEDULED','EXIT','PRE_RESTORE')),
    status       TEXT    NOT NULL CHECK (status IN ('SUCCESS','FAILED')),
    file_name    TEXT,
    sha256       TEXT,
    size_bytes   BIGINT,
    mirrored     BOOLEAN NOT NULL DEFAULT 0 CHECK (mirrored IN (0,1)),
    error_code   TEXT,
    CHECK (status <> 'SUCCESS' OR (file_name IS NOT NULL AND sha256 IS NOT NULL AND size_bytes IS NOT NULL))
);
