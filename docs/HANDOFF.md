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
