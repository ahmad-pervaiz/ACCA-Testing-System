# Migration validation — 29 November 2026

This is an implemented migration milestone, not a claim that every master requirement or production scenario is complete.

## Verified

- Backend Maven verification: 46 tests, zero failures, errors or skipped tests, with PostgreSQL integration enabled. Coverage includes account lifecycle, classroom ownership and enrollment, examination imports, grading, revisions, submissions, resources, assignments and report generation.
- Frontend ESLint and production webpack build passed, including TypeScript checks.
- Live HTTP checks passed for 16 ExamLedger pages, public catalog/discovery APIs, anonymous access rejection, CSRF enforcement and invalid credentials.
- All 15 legacy route/status smoke checks passed. These are HTTP checks, not proof that external Google Sheets operations work.
- Legacy grading suite: 11 passed and three explicit security TODOs. Those TODOs remain limitations of the preserved legacy service, not passing security tests.
- A disposable account completed registration, local SMTP verification, login, session rotation, authenticated profile access and logout through the Next.js proxy. The account was removed afterward.
- Four Flyway migrations validated against the local PostgreSQL database.
- Synthetic legacy import rehearsal checks isolated database import, historical results, replay rejection and refusal to import active examinations. Real exports are still required for reconciliation.

The local backend stopped during verification. It was restarted with a bounded Java heap; API readiness was confirmed before the successful HTTP rerun. A process restart is not a load or reliability test.

## Acceptance still required

- Real Google Sheets exports, reconciliation and approved cutover; the original integration remains available.
- Browser interaction, accessibility, responsive visual review, concurrency/load and full backup-restoration exercises.
- External object-storage adapter, binary assignment submissions and additional document previews.
- Comparison with the missing `examledger-academic.html` and separate complete master specification.
- Production SMTP, HTTPS configuration, deployment acceptance and operational monitoring.
- GitHub Actions activation and required-check branch protection. The connected credential rejected workflow creation; the workflow remains in `docs/ci/`.

Run the checks listed in the root README. With the local services ready, additionally run `node tests/examledger-smoke.mjs`, `node tests/local-smoke.mjs` and `node tests/auth-mail-smoke.mjs`. The email smoke test requires local Mailpit and Docker access for fixture cleanup. Run `python3 tests/migration_smoke.py` for the isolated import rehearsal.
