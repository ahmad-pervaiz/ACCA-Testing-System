# ExamLedger

**Learn. Practice. Achieve.**

An incremental migration of the existing ACCA Testing System to a multi-teacher educational platform using Next.js, Java 21, Spring Boot and PostgreSQL.

> Migration in progress. Accounts, classrooms, examinations, learning resources, assignments and analytics are implemented in the new backend. The original examination portal remains available until real-data reconciliation and production acceptance are complete. This is not yet a production-ready replacement.

## Repository

```text
frontend/             Existing Next.js application and ExamLedger UI
backend/              Java 21 Spring Boot modular monolith
backend/src/main/resources/db/migration/  Flyway schema migrations
docs/                 Architecture, validation and operational guides
scripts/              Database backup and local integration checks
tests/                Legacy regression and HTTP smoke tests
.github/              Ownership and contribution templates
docs/ci/              CI workflow draft awaiting GitHub authorization
google-apps-script/   Legacy backend retained for migration
```

## Run locally

Install Java 21, Maven 3.9+, Node 22 and Docker Compose. Copy `.env.example` to `.env` and set a random database password.

```sh
docker compose up -d database
# Export DATABASE_PASSWORD from your private local configuration.
mvn -f backend/pom.xml spring-boot:run
```

For local HTTP only, set `SESSION_COOKIE_SECURE=false` for the backend. Production requires HTTPS and secure cookies.

In another terminal:

```sh
cd frontend
npm ci
npm run dev -- --hostname 127.0.0.1 --port 3000 --webpack
```

Open http://localhost:3000. Next.js forwards `/api` to http://127.0.0.1:8080; configure `BACKEND_URL` to change it. PostgreSQL uses loopback port 55432. `docker compose up --build` can build/run the backend instead of local Maven.

Email verification requires configured SMTP and `MAIL_ENABLED=true`. For local development, `docker compose up -d mail` provides SMTP on port 1025 and a private inbox at http://localhost:8025; it sends no external email. See [identity and classroom setup](docs/identity-and-classrooms.md) for email and one-time administrator provisioning. No default credentials are provided. Existing Sheets accounts are not automatically imported.

## Validation

```sh
npm --prefix frontend run lint
npm --prefix frontend run build -- --webpack
node tests/legacy-exam.test.mjs
mvn -B -f backend/pom.xml verify
# With the isolated local database running and .env configured:
python3 scripts/run-backend-checks.py
```

Backend database tests require `EXAMLEDGER_DB_TESTS=true` and database credentials; otherwise they are skipped. The CI draft supplies a disposable PostgreSQL service when activated. A green unit-only build must not be described as a database integration pass.

## Migration documentation

- [Verified checks and outstanding acceptance work](docs/validation-status.md)
- [Assessment and target architecture](docs/migration-assessment.md)
- [Backend development](docs/backend-development.md)
- [Accounts and classroom enrollment](docs/identity-and-classrooms.md)
- [Legacy test baseline and limitations](docs/testing-baseline.md)
- [Examination engine](docs/examination-engine.md)
- [Learning resources and analytics](docs/learning-and-analytics.md)
- [Legacy import utility](docs/legacy-data-migration.md)
- [CI authorization status](docs/ci/README.md)
- [Backup and recovery](docs/backup-and-restore.md)
- [Contribution and Git workflow](CONTRIBUTING.md)
- [Original application setup](docs/legacy-setup.md)

The original application is preserved under the existing student, teacher and examination URLs, with an entry at `/legacy`. Its setup now runs from `frontend/`; its Apps Script source remains at the repository root. Do not disable Sheets or discard exports before reconciliation and cutover testing.

## Remaining migration work

Production cutover, full browser/load testing, external object-storage integration, binary assignment submissions and additional content-preview support remain pending. The current implementation includes manual questions and reusable banks, immutable examination revisions, server grading/timing, resource sharing, text assignments, CSV/Excel/PDF reports, reminders and a rehearsed legacy-import utility. GitHub CI activation requires workflow authorization. The Design B HTML and separate master specification were not available; current styling follows the supplied palette and text. See each milestone document for actual validation rather than assuming planned functionality is complete.
