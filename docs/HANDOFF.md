# Handoff

## 2026-12-27 · Account 1 · Batch 1 (baseline)
- Done: repo docs, Maven skeleton, data dir, instance lock, SPA fallback, ProblemDetail errors, CI.
- Status: built but untested (Maven Central blocked while authoring). CI is the first compile.
- Not yet: no database tables, no login/security (do not use with real data), no UI.
- Next: Batch 2a (V1/V2 migrations, API_CONTRACT.md), then 2b (security/auth), 2c (settings/audit/scripts).
- Open: a second launch only reports to the console; packaged .exe needs a visible message (2c). 2b must handle access-denied before the catch-all error handler.
