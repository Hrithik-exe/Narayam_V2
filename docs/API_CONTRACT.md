# API Contract v1

Locked for all accounts. Changes go through Account 1.

## Conventions
- Base `http://127.0.0.1:18080`. API under `/api`. JSON camelCase, UTF-8.
- Money: integer paise, field names end `Paise`. Dates `yyyy-MM-dd` (IST business date). Instants ISO-8601 UTC (`2026-12-27T14:30:00Z`). Times `HH:mm` (IST).
- Ids are integers. Updates send `version`; a stale one gives 409 `CONFLICT`.
- Lists marked *paged* take `page` (from 0), `size` (default 50, max 200) and return `{items,page,size,totalItems}`. Other lists return an array.
- `T?` means nullable. `PUT` takes the same fields as `POST` plus `version`.

## Security
- **Logged out:** every non-`/api` route (static files, SPA routes), `GET /api/setup/status`, `POST /api/setup`, `POST /api/auth/login`. Everything else under `/api` needs a session.
- **Session:** cookie `NARAYAM_SESSION`, opaque random token, `HttpOnly; SameSite=Strict; Path=/`. Only its SHA-256 is stored. No `Secure` flag (loopback HTTP). Passwords: BCrypt.
- **CSRF:** `csrfToken` is returned by login, setup and `GET /api/auth/me`. Send it as `X-CSRF-Token` on every POST/PUT/PATCH/DELETE (except login and setup, which require `Content-Type: application/json`).
- **Host check:** requests whose `Host` is not `127.0.0.1:18080` are rejected.
- **Roles:** `ADMIN` all. `COUNTER_STAFF` counter work. `AUDITOR` GET only (plus logout). Below: **A** = ADMIN, **S** = ADMIN + COUNTER_STAFF, **R** = any logged-in role.

## Errors (RFC 9457, `application/problem+json`)
`{"type":"about:blank","title":"Bad Request","status":400,"instance":"/api/...","code":"VALIDATION_FAILED","fields":[{"field":"nameEn","code":"NotBlank"}],"params":{}}`
The UI translates `code`; `title` is never shown. `fields` and `params` are optional.

| Status | Codes |
|---|---|
| 400 | `VALIDATION_FAILED`, `BAD_REQUEST`, `AMOUNT_MISMATCH`, `NAKSHATRA_REQUIRED`, `IMPORT_INVALID`, `CHECKSUM_MISMATCH`, `INTEGRITY_CHECK_FAILED` |
| 401 | `UNAUTHENTICATED`, `INVALID_CREDENTIALS` |
| 403 | `FORBIDDEN`, `CSRF_INVALID` |
| 404 | `NOT_FOUND` |
| 405 | `METHOD_NOT_ALLOWED` |
| 409 | `CONFLICT`, `ALREADY_INITIALIZED`, `USERNAME_TAKEN`, `LAST_ADMIN`, `INACTIVE_ITEM`, `QUOTA_EXCEEDED`, `IDEMPOTENCY_KEY_REUSED`, `ALREADY_CANCELLED`, `ALREADY_CONVERTED`, `CLOSURE_EXISTS` |
| 500 | `INTERNAL_ERROR`, `BACKUP_FAILED` |

## Setup and auth
| Endpoint | Role | Request → Response |
|---|---|---|
| `GET /api/setup/status` | open | → `{initialized}` (false while there are no users) |
| `POST /api/setup` | open | `{templeNameEn,templeNameMl,addressEn?,addressMl?,phone?,adminUsername,adminDisplayName,adminPassword}` → `Me` + cookie; 409 `ALREADY_INITIALIZED` |
| `POST /api/auth/login` | open | `{username,password}` → `Me` + cookie |
| `POST /api/auth/logout` | R | → 204 |
| `GET /api/auth/me` | R | → `Me` = `{id,username,displayName,role,csrfToken}` |
| `POST /api/auth/password` | S, AUDITOR | `{currentPassword,newPassword}` → 204 |

Password length 8-72 bytes. No default account or password exists.

## Settings, users, audit
`Settings` = `{templeNameEn,templeNameMl,addressEn?,addressMl?,phone?,hasLogo,receiptPrefix,fyStartMonth,upiId?,upiPayeeName?,printMode,allowStaffCalendarEntry,backupSecondaryDir?,autoBackupOnExit,printerHost?,printerName?,printerPort,version}`; `printerPort` is 1-65535 (default 9100, also used when omitted); `printMode` = `THERMAL_58|THERMAL_80|A5|A4|PREPRINTED`. `upiId` is null until a user enters it.

| Endpoint | Role | Request → Response |
|---|---|---|
| `GET /api/settings` | R | → `Settings` |
| `PUT /api/settings` | A | `Settings` without `hasLogo` → `Settings` |
| `GET /api/settings/logo` | R | → image or 404 |
| `PUT /api/settings/logo` | A | multipart `file` (PNG/JPEG/WebP, never SVG; max 1 MB) → 204 |
| `DELETE /api/settings/logo` | A | → 204 |
| `GET /api/users` | A, AUDITOR | → `[{id,username,displayName,role,active,version}]` |
| `POST /api/users` | A | `{username,displayName,role,password}` → user |
| `PUT /api/users/{id}` | A | `{displayName,role,active,version}` → user; 409 `LAST_ADMIN` |
| `POST /api/users/{id}/reset-password` | A | `{newPassword}` → 204 |
| `GET /api/audit?from&to&userId&entityType` | A, AUDITOR | paged `{id,occurredAt,username,role,action,entityType,entityId,beforeJson?,afterJson?,reason?}` |

Audit `action` = `CREATE|UPDATE|DEACTIVATE|DELETE|CANCEL|PRINT|SETUP|LOGIN|LOGOUT|PASSWORD_CHANGE|PASSWORD_RESET|IMPORT|BACKUP|RESTORE`; `entityType` = `USER|SETTINGS|DEITY|CATEGORY|POOJA|CALENDAR_ENTRY|RECEIPT|BOOKING|OCCURRENCE|CLOSURE|BACKUP`. `userId` is an `Integer`.

## Public branding (planned, Batch V3b)
Open without login, `GET` only.

| Endpoint | Response |
|---|---|
| `GET /api/public/branding` | 200 `{templeNameEn,templeNameMl,hasLogo}` once set up (`hasLogo:false` without a logo); 404 `NOT_FOUND` before setup |
| `GET /api/public/branding/logo` | PNG, JPEG or WebP only, never SVG; 404 `NOT_FOUND` if there is none |

## Catalog
- `Deity`/`Category` = `{id,nameEn,nameMl,sortOrder,active,version}`
- `Pooja` = `{id,deityId?,categoryId?,nameEn,nameMl,phoneticAliases?,pricePaise,variableAmount,requiresNakshatra,maxDailyQuota?,printToken,active,version}`; `phoneticAliases` is comma-separated.

| Endpoint | Role |
|---|---|
| `GET /api/deities`, `/api/categories`, `/api/poojas?q&activeOnly` | R |
| `POST` / `PUT /{id}` on each | A |

No DELETE: set `active:false`. `q` is a fuzzy EN/ML/alias search.

## Calendar (100% user-entered)
`Entry` = `{date,mapped,kollamYear?,kollamMonth?,kollamDay?,star1Id?,star1EndTime?,star2Id?,star2EndTime?,tithiEn?,tithiMl?,festivalEn?,festivalMl?,version?}`
Write permission (marked W): A, or COUNTER_STAFF when `allowStaffCalendarEntry` is true.

| Endpoint | Role | Request → Response |
|---|---|---|
| `GET /api/calendar/nakshatras`, `/months` | R | → `[{id,nameMl,nameEn}]` |
| `GET /api/calendar/{date}` | R | → `Entry`; unmapped is **200** `{date,mapped:false}`, never 404/500 |
| `GET /api/calendar?from&to` | R | → `[Entry]`, one per day |
| `PUT /api/calendar/{date}` | W | `Entry` → `Entry`. New date: omit `version`. Existing date without `version`, or a stale one: 409 `CONFLICT` |
| `DELETE /api/calendar/{date}` | W | → 204, the date becomes unmapped; 404 if it had no entry |
| `PUT /api/calendar/bulk` | W | `{entries:[Entry]}` → `{saved}` (all or nothing; same `version` rule per entry; also used by quick-fill) |
| `GET /api/calendar/template?format=csv\|xlsx` | W | → file |
| `POST /api/calendar/import?dryRun=true` | W | multipart `file` → `{dryRun,valid,invalid,errors:[{row,field,code}]}`; `valid`, `invalid`, `row` are `Integer` |

A missing calendar entry never blocks billing.

## Receipts
`NewReceipt` = `{devoteeName?,phone?,nakshatraId?,lines:[{type,poojaId?,quantity,unitPricePaise?,devoteeName?,nakshatraId?,poojaDate}],payment:{mode,cashPaise,upiPaise,cardPaise,bankPaise,tenderedPaise,utr?},occurrenceId?}`
- `type` = `POOJA|DONATION`. The label for donations is **സംഭാവന** (never any other word); the server sets donation names, and `poojaId` is null.
- `unitPricePaise` only for donations and `variableAmount` poojas; otherwise the server uses the catalog price.
- `mode` = `CASH|UPI|CARD|BANK|SPLIT`; the four amounts must sum to the total. `changePaise` is computed by the server.
- UPI is a static offline QR with manual confirmation. There is no gateway and no automatic "paid" status.

`createdBy` is an `Integer` user id. A receipt has at least one line and the lines add up to `totalPaise`.
`Receipt` = `{id,receiptNo,businessDate,createdAt,createdBy,devoteeName?,phone?,nakshatraId?,totalPaise,payment:{...,changePaise},lines:[{lineNo,type,poojaId?,nameEn,nameMl,unitPricePaise,quantity,amountPaise,devoteeName?,nakshatraId?,poojaDate}],printCount,cancelledAt?,cancelReason?}`

| Endpoint | Role | Request → Response |
|---|---|---|
| `POST /api/receipts` (header `Idempotency-Key`: UUID) | S | `NewReceipt` → 201 `Receipt` |
| `GET /api/receipts?from&to&q&mode&cancelled` | R | paged `Receipt` |
| `GET /api/receipts/{id}` | R | → `Receipt` |
| `POST /api/receipts/{id}/cancel` | A | `{reason}` → `Receipt` |
| `POST /api/receipts/{id}/print` | S | → `{printCount,duplicate}`; call when a print is requested. `duplicate` true (count > 1) shows `DUPLICATE/പകർപ്പ്` |
| `POST /api/receipts/{id}/escpos` | S | 1-bit raster body → 204 only if the port/spooler accepted it |
| `GET /api/receipts/devotees?phone` | S | → `[{devoteeName,phone,nakshatraId?}]` |

**Numbering:** same key + same body returns the original receipt; same key + different body is 409 `IDEMPOTENCY_KEY_REUSED`. `NR/{FY}/{00001}` (prefix from settings, FY like `2026-27`) is allocated in the receipt's own transaction:
`INSERT INTO receipt_sequences(series,fy,last_no) VALUES('MAIN',?,1) ON CONFLICT(series,fy) DO UPDATE SET last_no=last_no+1 RETURNING last_no`
**Sealing (same transaction):** insert the receipt (the database opens it), insert all lines, flush, then `DELETE FROM receipt_open WHERE receipt_id = ?`. Commit fails while the receipt is still open, and no line can be added later.
**Never use `SELECT ... FOR UPDATE`** (SQLite rejects it). A rollback returns the number, so there are no gaps. Receipts cannot be edited or deleted, only cancelled.

## Bookings and reminders
`Booking` = `{id,devoteeName,phone?,poojaId,quantity,nakshatraId?,recurrence,startDate,endDate?,gregorianMonth?,gregorianDay?,kollamMonth?,kollamDay?,notes?,active,version}`
`recurrence` = `ONCE|MONTHLY_NAKSHATRA|MONTHLY_GREGORIAN|ANNUAL_KOLLAM|ANNUAL_GREGORIAN`. Calendar-based dates come only from entered calendar entries or manual dates.
`Occurrence` = `{id,bookingId,dueDate,source,status,receiptId?,remindedAt?,remindedBy?,version,booking}`
`source` = `CALENDAR|RULE|MANUAL`; `status` = `PENDING|CONVERTED|SKIPPED`. `remindedAt`/`remindedBy` record that staff marked it as reminded, never that anything was sent.

| Endpoint | Role | Request → Response |
|---|---|---|
| `GET /api/bookings?q&activeOnly` | R | paged `Booking` |
| `POST /api/bookings`, `PUT /api/bookings/{id}` | S | `Booking` → `Booking` |
| `GET /api/bookings/{id}/occurrences` | R | → `[Occurrence]` by `dueDate` |
| `POST /api/bookings/{id}/occurrences` | S | `{dueDate}` → manual `Occurrence` |
| `GET /api/reminders?window=TODAY\|DAYS_3\|DAYS_7\|OVERDUE` | R | → `{items:[Occurrence],warnings:[{bookingId,unmappedHorizonReached,nextDayMissing}]}`; a booking with no date yet can still warn |
| `POST /api/reminders/{occurrenceId}/reminded` | S | `{version}` → `Occurrence` |
| `POST /api/reminders/{occurrenceId}/skip` | S | `{version}` → `Occurrence` |
| `GET /api/reminders/priest-sheet?date` | R | → `[{poojaNameEn,poojaNameMl,devoteeName,nakshatraId?,quantity,receiptNo?}]` |

Convert-to-receipt: `POST /api/receipts` with `occurrenceId`; the occurrence becomes `CONVERTED` in the same transaction (else 409 `ALREADY_CONVERTED`). Messages are copied or opened with `wa.me` by the UI; nothing is recorded as "sent".

## Closures and reports
| Endpoint | Role | Request → Response |
|---|---|---|
| `GET /api/closures/preview?date` | S | → `{businessDate,cashReceiptsPaise}` for the logged-in user |
| `POST /api/closures` | S | `{businessDate,openingCashPaise,countedCashPaise,notes?}` → `Closure` (adds `id,expectedCashPaise,variancePaise,closedAt,userId,userDisplayName`); 409 `CLOSURE_EXISTS` |
| `GET /api/closures?from&to` | R | paged `Closure` |
| `GET /api/reports/summary?from&to` | R | → `{totalPaise,receiptCount,cancelledCount,byMode:[{mode,amountPaise}],byDay:[{date,amountPaise}],topPoojas:[{poojaId,nameEn,nameMl,quantity,amountPaise}],donationPaise}` |
| `GET /api/reports/{receipts\|poojas\|donations\|closures}.xlsx?from&to` | A, AUDITOR | → file |

One closure per user per business date. `expectedCashPaise` = `openingCashPaise` + the `cashPaise` of that user's non-cancelled receipts that day (including the cash part of `SPLIT`). A closure is not recalculated later. `userId` is an `Integer`.

Totals exclude cancelled receipts.

## Backups
`Backup` = `{id,createdAt,triggerType,status,fileName?,sha256?,sizeBytes?,mirrored,errorCode?}`
`triggerType` = `MANUAL|SCHEDULED|EXIT|PRE_RESTORE`; `status` = `SUCCESS|FAILED`.

| Endpoint | Role | Request → Response |
|---|---|---|
| `GET /api/backups/status` | R | → `{lastStatus?,lastSuccessAt?,lastFailureAt?}` (no file details) |
| `GET /api/backups` | A, AUDITOR | → `[Backup]` |
| `POST /api/backups` | A | → `Backup` (`VACUUM INTO` + `.sha256`) |
| `POST /api/backups/{id}/restore` | A | `{adminPassword}` → 202 `{restartRequired:true}` after checksum, `integrity_check` and a `PRE_RESTORE` snapshot |

## Database mapping (for entities)
| SQL | Java |
|---|---|
| `INTEGER` (all ids) | `Integer` |
| `BIGINT` (money, sequence, size) | `Long` |
| `BOOLEAN` | `Boolean` |
| `TEXT` | `String`; dates and instants need an `AttributeConverter` to `String`; enums use `EnumType.STRING` |
| `BLOB` | `byte[]` |

Shared converters and the new error codes arrive in Batch 2b.
