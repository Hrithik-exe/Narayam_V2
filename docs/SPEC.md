# Narayam Spec (v1)

## App
Offline-first bilingual (ml/en) Kerala temple Windows desktop app. One Spring Boot fat JAR serves the React `dist/` from `static/` on a single origin, `127.0.0.1:18080`, with SPA fallback; wrapped with JDK `jpackage` into a Windows `.exe`.

## Stack
JDK 25 LTS (Temurin), Spring Boot 4.1.4 (Hibernate 7, Jackson 3), `spring-boot-starter-flyway`, `org.xerial:sqlite-jdbc` + `hibernate-community-dialects`, Apache POI 6.0.1 (`poi-ooxml`), React 19.3.1, Vite 8.4.5, TypeScript 6.x, Tailwind v4 (`@tailwindcss/vite`, `@import "tailwindcss";`, no `tailwind.config.js`).

## Data and core
- Data dir: `NARAYAM_DATA_DIR`, else `%LOCALAPPDATA%\Narayam`; never Program Files.
- `narayam.lock` single-instance lock.
- SQLite: WAL, `foreign_keys=ON`, `busy_timeout=5000`, Hikari pool 1. Flyway; `ddl-auto=validate`.
- Money in integer paise, shown as `₹1,23,456.00` with tabular numerals.
- UTC timestamps, IST business dates (`yyyy-MM-dd`).
- RFC 9457 ProblemDetail + error codes. Rolling UTF-8 Logback logs.

## Features
1. **Setup/Auth/RBAC:** first-run wizard (temple profile + first ADMIN; blocks re-init; no default password). BCrypt; opaque SHA-256 DB sessions (HttpOnly, SameSite=Strict, CSRF). Roles ADMIN, COUNTER_STAFF, AUDITOR (read-only). Static UI files and SPA routes are permitted without login.
2. **Settings/Users:** bilingual temple profile and logo, receipt prefix, FY start month, user-entered UPI ID, print mode, `allow_staff_calendar_entry`, user CRUD/reset, secondary backup dir, `auto_backup_on_exit`.
3. **Catalog:** deities, categories, poojas (EN/ML, phonetic aliases, paise, `variable_amount`, `requires_nakshatra`, `max_daily_quota`, `print_token`, `active`, `@Version`). Deactivate only. No `@Min` on strings.
4. **Donations:** `variable_amount` flow; separate reporting/series if needed. Label `സംഭാവന` (never `തര്‍പ്പണ`).
5. **Manual calendar** (100% user-entered; zero astro/sankramam math):
   - Static seeds: `nakshatras` (1-27, `@Min(1) @Max(27)`), `kollavarsham_months` (1-12).
   - `calendar_entries`: `gregorian_date` PK, Kollam Y/M/D, star 1/2 + end time, tithi EN/ML, festival EN/ML.
   - Single, quick-fill, bulk grid, CSV/XLSX template + `dryRun` import.
   - Unmapped date returns `mapped:false` (never 404/500) and never blocks billing.
6. **Counter/Receipts:**
   - Keys: F2 devotee, F4 pooja, F8 pay, Ctrl+Enter issue/print, Esc clear.
   - Fuzzy EN/ML/phonetic search; multi-line cart.
   - CASH, UPI, CARD, BANK, SPLIT + UTR + change. Static offline UPI QR, manual confirm, no gateway.
   - `Idempotency-Key`. Gapless atomic `NR/{FY}/{00001}` via `receipt_sequences` in the same transaction; never `SELECT ... FOR UPDATE`.
   - Snapshot names/prices. Immutable: cancel with reason, no delete. Reprint count + `DUPLICATE/പകർപ്പ്` watermark.
7. **Print:** bundled Noto Sans Malayalam + Inter (`.woff2`, no CDNs, line-height >= 1.55). HarfBuzz-safe `@media print` (58/80mm, A5, A4, preprinted, prasad token, QR). Optional 1-bit ESC/POS raster (port 9100 or spooler); never raw Malayalam text.
8. **Repeat bookings/reminders:** ONCE, MONTHLY_NAKSHATRA (entered calendar or manual dates), MONTHLY_GREGORIAN, ANNUAL_KOLLAM, ANNUAL_GREGORIAN. Today/3d/7d/Overdue views, copy bilingual message, `wa.me` link, convert to receipt, printable Priest Daily Vazhipadu Sheet.
9. **Closures/Reports:** shift close with cash variance; KPIs and charts; POI `.xlsx` (receipts, poojas, donations, closures) with Malayalam Unicode and exact paise sums.
10. **Backups:** `VACUUM INTO` + `.sha256`; 30-day/12-month retention; mirror dir; scheduled and exit hook. Restore needs admin password, checksum, `integrity_check`, PRE_RESTORE snapshot, restart swap.
11. **Audit:** append-only `audit_logs` (before/after JSON, user/role, reason) with SQLite BEFORE UPDATE/DELETE abort triggers; UI diff viewer.
12. **UI/i18n:** ivory `#FAF8F4`, white, slate `#1E242B`, maroon `#7A1E24`, brass `#B5822A`. `en.json`/`ml.json` only; EN|മലയാളം toggle; fits 1366x768 and 1920x1080.

## Out of scope (v1)
Android/LAN multi-device, festival mode, computed panchangam, online payment gateways.

## Nakshatra seed order (1-27)
അശ്വതി, ഭരണി, കാർത്തിക, രോഹിണി, മകയിരം, തിരുവാതിര, പുണർതം, പൂയം, ആയില്യം, മകം, പൂരം, ഉത്രം, അത്തം, ചിത്തിര, ചോതി, വിശാഖം, അനിഴം, തൃക്കേട്ട, മൂലം, പൂരാടം, ഉത്രാടം, തിരുവോണം, അവിട്ടം, ചതയം, പൂരുരുട്ടാതി, ഉത്രട്ടാതി, രേവതി
