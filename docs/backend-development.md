# Backend development

The backend is an incremental replacement inside the existing repository. The existing Next.js application now resides in frontend/, alongside new Java-backed screens. Legacy routes remain available for migration continuity. Creating database tables does not implement the corresponding product features.

## Local prerequisites

Java 21, Maven 3.9+, Docker Compose, Node 22 and npm. No paid services are required.

1. Copy `.env.example` to `.env` and replace the database password with a random value.
2. Run `docker compose up -d database`.
3. Export `DATABASE_PASSWORD` from your local configuration, then run `mvn -f backend/pom.xml spring-boot:run` with Java 21.
4. Check `http://localhost:8080/actuator/health`.

Alternatively, `docker compose up --build` builds and starts the backend with PostgreSQL. The local Compose ports bind only to loopback. Production requires HTTPS and secure cookies; the local Compose cookie override is not production configuration.

The default security policy denies anonymous API access, retains CSRF protection and disables form/basic authentication. Account workflows are implemented; see identity-and-classrooms.md. API documentation is disabled by default; when enabled, it requires an administrator.

## Schema ownership

Flyway is the only schema writer; Hibernate validates rather than modifying tables. V1 owns identity/classrooms and database sessions; V2 examinations/results; V3 resources/operations. Published-version immutability, membership checks, attempt limits and job leasing must also be enforced by feature services. The schema alone does not implement those policies.

Teacher-owned relationships use composite foreign keys to prevent linking a classroom or question from another teacher. Responses reference both their attempt version and an examination question belonging to that version. A unique result per attempt supports idempotent grading transactions.

## Checks

```sh
mvn -B -f backend/pom.xml verify
npm --prefix frontend run lint
npm --prefix frontend run build -- --webpack
node tests/legacy-exam.test.mjs
```

Use a disposable database for migration tests. Never point tests at production. The backend Docker build runs unit/security tests; PostgreSQL integration checks run with EXAMLEDGER_DB_TESTS=true; the CI draft includes a disposable PostgreSQL service.
