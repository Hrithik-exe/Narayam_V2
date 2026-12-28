# Handoff

## 2026-12-27 · Account 1 · Batch 1 (baseline)
- Done: repo docs, Maven skeleton, data dir, instance lock, SPA fallback, ProblemDetail errors, CI.
- Status: built but untested (Maven Central blocked while authoring). CI is the first compile.
- Not yet: no database tables, no login/security (do not use with real data), no UI.
- Next: Batch 2a (V1/V2 migrations, API_CONTRACT.md), then 2b (security/auth), 2c (settings/audit/scripts).
- Open: a second launch only reports to the console; packaged .exe needs a visible message (2c). 2b must handle access-denied before the catch-all error handler.

## 2026-12-27 · Account 1 · Batch 2a (branch 1/batch-2a)
- Done: V1 (users, sessions, settings, audit_logs), V2 (domain tables, seeds, receipt guards), API_CONTRACT.md.
- Status: SQL tested with plain SQLite only; Flyway and Hibernate have not run it. No endpoints exist yet.
- Accounts 2-5: follow API_CONTRACT.md, including the type mapping (ids are Integer, money is Long).
- Next: Batch 2b (security/auth, shared converters, error codes), then 2c (settings/audit/scripts).
- Open: check English spellings of nakshatra/month names; second launch needs a visible message (2c).

## 2026-12-27 · Account 2 · Batch 2-1 (branch 2/pooja-entities)
- Done: Deity, Category, Pooja entities and repositories (no delete methods). Merged, CI green.
- Status: compiles in CI; Flyway and Hibernate validation have not run (no startup test yet).
- Account 1 (2c, V3, contract): reminded status, closure uniqueness and cash formula, printer host, Print DTO, UPI payload, missing error codes, restore startup hook. Cancel stays ADMIN-only.
- Account 5: please add a Spring startup test so CI checks schema mapping and queries.

## 2026-12-27 · Account 2 · Batch 2-2 (branch 2/calendar-entities)
- Done: calendar entities, read-only lookup repositories, entry repository with two-star nakshatra query.
- Status: built but untested; JPQL and schema mapping are unchecked until the app starts. No service or endpoints yet.
- Open: which date counts when a star covers two days; unentered gaps before a match; contract has no calendar delete.
- Next: Batch 2-2b (next-nakshatra service, unmappedHorizonReached, Entry DTO).

## 2026-12-27 · Account 2 · Batch 2-2b (branch 2/calendar-logic)
- Done: next-nakshatra service and result, calendar Entry DTO and mapper. No endpoints.
- PROVISIONAL, ask the temple priest: consecutive days with one star count once, on the last first-star day (pickDay).
- Bookings (2-4): do not auto-save a date when nextDayMissing is true; show gap and horizon warnings for manual choice.
- Status: built but untested in Maven; star logic checked only with a scratch harness, so Account 5 should add tests.

## 2026-12-27 · Account 5 · Batch 5-1 (branch 5/startup-tests)
- Done: startup/schema, pooja and calendar tests on a real temp SQLite database (5 files under backend/src/test/).
- Status: built but untested (Maven Central unreachable); GitHub Actions is the first run.
- Account 1 (V3): new receipt_lines can be inserted on an old or cancelled receipt (reproduced in plain SQLite).
- Account 1 (V3): block that, but keep same-transaction creation of a receipt and its lines working; no test added yet.

## 2026-12-27 · Account 3 · Batch 3-1 (branch 3/frontend-baseline)
- Done: frontend baseline (Vite, React, TS, Tailwind v4, offline fonts, blank themed page); no i18n keys yet, no `test` script.
- Status: npm run build passed on Node 24 while authoring; GitHub Actions and Windows have not run it.
- Account 1 gaps: (1) public branding endpoint (temple name/logo before login); (2) endpoint listing a booking's occurrences.
- Account 1 gaps: (3) `topPoojas` should return `poojaId` for counter tiles; (4) backup status for `COUNTER_STAFF`, else UI hides it for staff.
- Next: Batch 3-2 (i18n, api, utils, types) after owner approval.

## 2026-12-27 · Account 3 · Batch 3-2 (branch 3/core-client-i18n)
- Done: contract types, paise/IST helpers, API client (`request`, `requestBlob`, `ApiError`), i18n (`useI18n`); not wired into the UI yet.
- Status: build and temporary money/date checks passed while authoring; no live endpoints, so the client is untested against the backend.
- i18n keys (Account 4): app.name, language.*, common.loading, actions.*, roles.*, paymentModes.*, receipt.donation, errors.*; add new keys to BOTH json files.
- Next: Batch 3-3 (session guard, app shell, language toggle) after owner approval; Account 5 can add tests for utils/format.ts and api/client.ts.

## 2026-12-27 · Account 3 · Batch 3-3 (branch 3/app-shell-routing)
- Done: react-router, session guard (`useSession`), app shell, language toggle; new keys `session.*` in both json files. No pages or nav links yet.
- Status: build passed and UI checked with temporary stand-in replies while authoring; live backend flow is untested until Batch 2b.
- Account 1 (contract): confirm numeric types assumed for `createdBy`, `userId`, and import `valid`/`invalid` counts.
- Next: Batch 3-4 (Setup wizard, Login) after owner approval; pages go in `App.tsx` routes inside `SessionGate`.

## 2026-12-27 · Account 3 · Batch 3-4 (branch 3/setup-and-login)
- Done: Setup wizard and Login pages, route guards (/setup, /login); new keys `auth.*`, `fields.*`, `validation.*` in both json files.
- Status: build and temporary browser checks passed while authoring; live backend flow is untested until Batch 2b.
- Account 1 (2b): setup and login must return `Me` + cookie; `fields[].field` should use request names. Login logo waits for public branding.
- Next: Batch 3-5 (Counter foundation) after owner approval; Account 5 can add page and guard tests.

## 2026-12-27 · Account 4 · Batch 4-1 (branch 4/ui-primitives)
- Done: Button, TextField/Select/Textarea, Card, Badge, Alert/EmptyState/ErrorState in components/ui; no new keys or packages.
- Status: npm ci and npm run build passed while authoring; no page uses the components yet, so CI only type-checks them.
- Account 1 (contract): Occurrence lacks unmappedHorizonReached/nextDayMissing and status/source values; Closure has userId but no name, and COUNTER_STAFF cannot read /api/users.
- Account 1 (contract): no calendar day delete/unmap; no logo removal; backup status/triggerType and audit action/entityType values are unlisted.
- Next: Batch 4-2 (dialog, toast, data table, tabs) after owner approval.

## 2026-12-27 · Account 4 · Batch 4-2 (branch 4/ui-composites)
- Done: Dialog/ConfirmDialog, useToasts/ToastRegion, DataTable and Tabs in components/ui; no new keys or packages.
- Status: npm ci, npm run build and a temporary browser check passed while authoring; no page uses the components yet.
- Usage: onConfirm should return the request promise so failures show in the dialog; page toasts sit behind an open modal.
- Account 3: Dashboard, Reminders and Settings will need routes in App.tsx and navigation links in AppShell.tsx.
- Next: Batch 4-3 (first page slice) after owner approval.

## 2026-12-27 · Account 4 · Batch 4-3 (branch 4/settings-calendar)
- Done: Settings shell with Calendar tab (month view, add/edit one day); new `settings.*` and `calendar.*` keys in both json files.
- Status: build and a stand-in-reply browser check passed while authoring; live backend untested until calendar endpoints exist.
- Account 3: add route `/settings` -> `pages/Settings/SettingsPage.tsx` inside AppShell, plus a nav link (label `settings.title`).
- Account 1 (contract): define PUT for a new date (sent without `version`) and return 409 `CONFLICT` if the date already has a row.
- Next: Batch 4-4 (calendar CSV/XLSX template and import) after owner approval.

## 2026-12-28 · Account 1 · Batch 2b (branch 1/auth-security)
- Done: setup, login/logout/me/password, DB sessions, CSRF, roles, host check, date converters, error codes.
- Status: built but untested while authoring; CI is the first compile and SchemaStartupTest the first startup check. No tests yet for login, CSRF or roles (Account 5).
- Accounts 2-5: user = `@AuthenticationPrincipal AuthService.Principal`; admin-only = `@PreAuthorize("hasRole('ADMIN')")`. Converters are automatic, except on `@Id` (use `String` for the calendar date id).
- Choices not in the contract: sessions last 12 hours; host check also accepts `localhost` on any port; `/api/health` is open but not implemented.
- Next: V3 (receipt_lines guard), which must land before any `receipt/` code; then pending contract gaps (public branding endpoint and the others logged above) and 2c (settings, users, audit, scripts). Setup and login are not audited until 2c.

## 2026-12-28 · Account 1 · Batch V3a (branch 1/v3-schema-contract)
- Done: V3 (receipt sealing, reminded_at/by, printer fields, unique closure per user/day, one occurrence per receipt), contract additions, `CLOSURE_EXISTS`.
- Status: SQL tested in plain SQLite; Flyway and Hibernate first run it in CI.
- Account 2 (receipts): in one transaction save the receipt, save all `receipt_lines`, call `entityManager.flush()`, then run `DELETE FROM receipt_open WHERE receipt_id = ?`. Commit fails if it stays open. Validate totals first (`AMOUNT_MISMATCH`) and check for an existing closure first (`CLOSURE_EXISTS`); a raw database error becomes `INTERNAL_ERROR`.
- Accounts 3/4: add `errors.CLOSURE_EXISTS` to en.json and ml.json; contract changed for reminders (now `{items,warnings}`), printer settings, calendar delete, backup status, closures, `topPoojas`.
- Account 5 (next): seal bypass attempts, zero-line and mismatched-total seal, commit while open (needs a non-rollback test), lines on old/cancelled receipts, 401/403, CSRF, read-only AUDITOR, setup re-run blocked, host check.
- Next: V3b (public branding endpoints), then 2c (settings, users, audit, scripts).

## 2026-12-28 · Account 1 · Batch V3b (branch 1/v3b-branding)
- Done: `GET /api/public/branding` and `/logo` (open, GET only); `Settings` maps the V3 printer columns.
- Status: built but untested while authoring; CI compiles and runs SchemaStartupTest, which does not call these endpoints.
- Account 3: LoginPage can now show branding (404 before setup); add `errors.CLOSURE_EXISTS` to en.json and ml.json if still missing.
- Account 5 (now): V3a sealing, 2b login/roles/CSRF/host check, and branding (404 before setup, only three fields, SVG logo not served, non-GET refused).
- Note: API_CONTRACT.md still says "planned" above the branding table; fix with the next contract change.

## 2026-12-28 · Account 1 · Batch 2c-1 (branch 1/2c-audit)
- Done: append-only audit service and `GET /api/audit` (ADMIN, AUDITOR). SecurityConfig not touched; the controller's `@PreAuthorize` handles roles.
- Status: built but untested while authoring; CI compiles and validates the table mapping, but nothing calls the service or endpoint yet.
- Use (Account 2, 2c-2, 2c-3), inside the same `@Transactional` as the change:
  `auditService.record(AuthService.Principal actor, AuditLog.Action action, AuditLog.EntityType entityType, String entityId, Object before, Object after, String reason)`
  `actor` null = system. `before`/`after` are DTOs or maps (not bare strings); credential-named fields are dropped. Do not pass lazy entities or secrets in `reason`.
- Not recorded yet: setup (2c-3), login and password (2c-2).
- Contract follow-up: document the optional `action` filter and the `system` / `SYSTEM` actor.
- Account 5: 401, COUNTER_STAFF 403, filters including IST day edges, paging, credential redaction.

## 2026-12-28 · Account 1 · Batch 2c-2 (branch 1/2c-users)
- Done: `/api/users` list/create/update/reset-password; audit for login (success and failure), logout, password change/reset, user create/update/deactivate.
- Status: built but untested while authoring; CI compiles, but no test calls these endpoints.
- Rules: AUDITOR may list users (contract); last active ADMIN gives `LAST_ADMIN`; deactivating yourself gives `FORBIDDEN`; role change, deactivation and reset end that user's sessions, own password change keeps only the current one.
- Failed logins are LOGIN rows with `success:false`; unrecognised usernames are not stored.
- Account 5: roles (401/403 with valid bodies), last admin, duplicate username, session revocation, failed-login audit row persists, no hashes in any response or audit JSON.
- Still open: add the `action` filter and `system`/`SYSTEM` actor to API_CONTRACT.md (2c-3 or a docs pass); setup audit (2c-3).
