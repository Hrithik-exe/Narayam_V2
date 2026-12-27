# Narayam

Offline-first bilingual (ml/en) Kerala temple Windows desktop app. Full spec: `docs/SPEC.md`. Status: `docs/HANDOFF.md`.
API contract: `docs/API_CONTRACT.md` (arrives in Batch 2a).

Fresh build under `com.narayam`. Never import legacy `app.counter` or A-E designs; flag leftovers.

## Ownership (never edit another account's paths)
- **1 (Architect):** `.gitignore`, `CLAUDE.md`, `docs/{SPEC,API_CONTRACT,HANDOFF}.md`, `backend/pom.xml`, `backend/src/main/resources/`, `com/narayam/{NarayamApplication,config,security,common,auth,settings,audit}`, `scripts/{build-windows.ps1,start.bat}`, `.github/workflows/ci.yml`
- **2:** `backend/src/main/java/com/narayam/{pooja,calendar,receipt,booking,reminder,print,report,backup}/`
- **3:** `frontend/` root configs, `public/fonts/`, `src/{main.tsx,App.tsx,api,i18n,layouts,types,utils,styles,components/print,pages/{Login,Setup,Counter,Receipts,Bookings}}/`
- **4:** `frontend/src/{components/ui,pages/{Reminders,Dashboard,Settings}}/` (Calendar, Reports, Users, Audit, Catalog are tabs here)
- **5:** `backend/src/test/`, `frontend/src/**/*.test.*`, `scripts/dev.ps1`

Schema changes: request from Account 1 (Flyway files live in `resources/`). Never edit an applied migration.

## Hard rules
- Money: integer paise (`long` / BIGINT). No floats.
- Time: store UTC; business dates are IST `yyyy-MM-dd`.
- Errors: RFC 9457 ProblemDetail + `code`; no UI sentences from the backend.
- UI text only in `en.json` / `ml.json`.
- Calendar is 100% user-entered. No astronomy or sankramam math.
- Donation label is `സംഭാവന`, never `തര്‍പ്പണ`.
- Never `SELECT ... FOR UPDATE` (SQLite rejects it).
- Receipts are never deleted, only cancelled with a reason.
- `audit_logs` is append-only (abort triggers on UPDATE/DELETE).
- Backups use `VACUUM INTO`, never a raw file copy.
- `spring-boot-starter-flyway`, never bare `flyway-core`.
- No mocks, placeholders, dummy buttons or "coming soon". No fake printed/saved/sent/paid/backed-up status. No silent failures.
- Never skip or weaken tests.
- Never commit secrets, passwords, UPI ID, temple name, real devotee data or `.patch` files.

## Workflow
- Before each task, list the files to create/touch and wait for the owner's OK.
- Deliver one unified `.patch` (git apply compatible, LF); do not repeat file contents in chat.
- Give a numbered beginner guide; label every command block Command Prompt or PowerShell.
- End with a 5-line plain-text handoff note.
- Branch `<account>/<task>`. No push to `main` (except the approved baseline), no force-push. The owner commits and pushes.
- Say "built but untested" if Maven Central or npm is unreachable; CI is the check.

## Build
`cd backend` then `mvn -B verify` (JDK 25).
