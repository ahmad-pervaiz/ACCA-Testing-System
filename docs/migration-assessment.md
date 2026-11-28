# ExamLedger migration assessment

Status: initial source assessment; implementation has not started.

## Scope and evidence

The existing repository is the migration source. The requirements in the conversation define the current target. Neither the separate master specification nor `examledger-academic.html` was found in the inspected workspace. The untracked `ui.txt` describes an unrelated cinematic design and is excluded from this work.

Inspected the directory inventory, dependencies, authentication and session helpers, Sheets adapter, server actions, examination types/schema, Zustand store, Apps Script handlers, shared component structure and examination lifecycle. This is not a claim that every page has been visually or functionally tested.

Baseline validation: `npm run lint` and `npx tsc --noEmit` passed. Live Google integration, browser journeys, production build, and concurrency/security tests remain unverified. No automated test script exists in package.json.

## Current architecture and directory structure

- Root: Next.js 16.3.6, React 19.2.8, TypeScript, Tailwind 4, Zod, Zustand; npm scripts for development, build, start and lint.
- `src/app`: public landing, student registration/login/password recovery/dashboard, teacher login/dashboard/JSON creation/review/results, examination entry/room/results.
- `src/components/ui`: reusable button, input, badge, card, dialog and progress primitives.
- `src/components/shared`: branding, portal shell, authentication layout and theme control.
- `src/lib/actions`: Next.js authentication, mock management and examination server actions.
- `src/lib/sheets.ts`: server-only Google Apps Script transport with retries and redirect handling.
- `src/lib/session.ts`, `auth.ts`, `src/proxy.ts`: HMAC cookie sessions and route/role checks.
- `src/lib/types.ts`, `mockSchema.ts`, `constants.ts`: data contracts, combined JSON validation and configuration.
- `src/store/examStore.ts`: persisted examination response/navigation/flag cache.
- `google-apps-script/Code.gs`: account storage, reset emails, mock CRUD, examination sessions and grading in Google Sheets.
- `public`: images and template assets. `.env.local.example`: legacy configuration template.

Next.js authenticates users and calls Apps Script. Apps Script stores questions, responses and other structured fields as JSON in sheet rows. Teacher operations use a shared secret. Students use email/password; the teacher uses one configured email/password. This is not a multi-tenant system.

## Existing behavior and disposition

| Area | Evidence and migration decision |
| --- | --- |
| Registration/login/reset | Preserve user journeys; replace credential checking and reset mail service with Spring Security workflows. |
| JSON creation/review | Preserve combined-file compatibility and preview/editor; Java becomes authoritative validator and adds split imports. |
| CBT navigation/flags/answers | Retain React interactions and Zustand; key cached state by authenticated user and attempt. |
| Timer/recovery/autosave | Preserve UI; replace storage with transactional attempts, server clock/deadlines and versioned response saves. |
| Grading/results | Apps Script already grades server-side and strips keys from examination payloads. Move authority to Java and introduce release policies. |
| Teacher results/dashboard | Retain useful presentation; scope every query by teacher ownership and classroom access. |
| Shared UI | Refactor tokens, branding, layouts and accessibility for Design B. |
| Sheets/session adapter | Replace after parity and migration verification; retain legacy application during transition. |

Missing target capabilities include verified teachers, administrators, classrooms/enrollment, resource storage, question banks/versioning, multiple question types, scheduled workflows and comprehensive analytics.

## Security findings

1. Public Apps Script student endpoints accept identifiers without authenticating the caller. Next.js route checks do not protect direct calls to that deployment. Session/result reads and answer review need identity-bound authorization.
2. Apps Script save and submit handlers do not enforce the recorded deadline. Submission can proceed without an existing examination session. A server-anchored display alone does not enforce time limits.
3. Password hashing is one SHA-256 digest of `password + ':' + salt`, stored as hex. Require password reset on migration; do not treat these as bcrypt hashes.
4. Signed cookie payloads have no server-checked expiry/revocation. Browser cookie lifetime is insufficient for revocation or replay prevention.
5. Script-wide locking serializes operations but is not a replacement for normalized constraints and transactional concurrency controls.

Target: database-backed secure sessions, BCrypt passwords, CSRF protection, verified email, role checks plus resource ownership/membership checks, throttled authentication/invitation flows, audited privileged changes, private storage and answer-key DTO separation. Test cross-tenant access explicitly.

## Proposed Java modular monolith

Java 21, Maven, Spring Boot, Security, Data JPA/Hibernate, PostgreSQL, Flyway, Jackson, Scheduler and OpenAPI. Feature packages: identity, teachers, catalog, classrooms, questions, examinations, attempts, grading, resources, assignments, analytics, notifications, jobs, audit and migration. Controllers expose DTOs; services own transactions and policies; repositories cannot substitute for authorization. Avoid exposing JPA entities directly.

A teacher workspace is the ownership boundary; students are global users with many approved classroom memberships. Administrator operations require explicit privileges and auditing. Next.js handles presentation and API transport, with no duplicate grading or authorization authority.

## Proposed PostgreSQL schema

Use UUID primary keys, UTC timestamps, foreign keys and indexed access paths. This is a proposed model, not an applied migration.

| Domain | Tables and key constraints |
| --- | --- |
| Identity | users (unique normalized email, password hash, verification/status), roles, user_roles, student_profiles, teacher_profiles, verification_tokens, password_reset_tokens, sessions |
| Teacher approval | teacher_verifications (reviewer, decision, reason, timestamp), teacher_subjects |
| Catalog | qualifications, subjects, chapters, topics with explicit parent foreign keys |
| Classrooms | classrooms (owner, subject, batch, enrollment policy), invitation_codes (hashed token, expiry, revocation), enrollments (unique classroom/student, approval state) |
| Question banks | question_banks (owner), questions, question_versions, question_options, answer_keys; immutable published versions |
| Examinations | examinations (owner/classroom), examination_versions, examination_version_questions (unique position), scheduling and release policy |
| Attempts/results | attempts (student, version, attempt number, start/deadline/state), responses (unique attempt/version-question), results (unique attempt), result_items |
| Learning | resources (owner, visibility, object key/link, metadata), resource_classrooms, resource_bookmarks, resource_completions |
| Assignments | assignments, assignment_submissions, assignment_feedback |
| Operations | notifications, outbox_events, background_jobs (lease, retries, deduplication), audit_logs, migration_runs, legacy_id_mappings |

Use checks for positive durations/marks and valid scheduling intervals. Lock attempt rows for submission; a unique result per attempt makes retries idempotent. Reject late answer updates; timeout workers grade persisted responses. Enforce that a response question belongs to the attempt version. Composite ownership relationships and service checks must prevent cross-workspace references. Index due jobs, active deadlines, classroom memberships and teacher-owned content.

## Data migration and cutover

1. Inventory and export Students, Mocks, Sessions and Results with original headers and identifiers; securely retain checksummed originals. No production exports are currently available for validation.
2. Stage imports with source identifiers and migration run IDs. Validate duplicates, normalized emails, orphaned records, malformed JSON, dates, question numbers, score totals and batch mappings. Quarantine invalid records with reasons; never silently drop them.
3. Map the legacy teacher to an explicitly approved account and batches to reviewed classrooms. Preserve historical results even where recomputation differs; report discrepancies instead of rewriting history.
4. Import students as reset-required accounts; issue single-use expiring reset tokens through a configured mail provider. Do not import old sessions or grant verified status implicitly.
5. Snapshot examination versions and preserve legacy IDs. Reconcile entity counts, per-student history, score distributions and individual samples.
6. Rehearse backup restoration and rollback. Freeze legacy writes for final export/import. Complete or explicitly migrate active attempts; do not lose in-flight answers.
7. Switch the frontend only after reconciliation and acceptance tests. Keep exports and the legacy deployment read-only for the agreed retention period. Avoid uncontrolled dual writes.

## Frontend and repository strategy

Retain this Next.js application and Git history. Move it to `frontend/` only after baseline checks and path/deployment changes can be validated. Add `backend/`, `docs/`, `scripts/`, `.github/workflows/`, Docker Compose and a non-secret environment template incrementally. Preserve unrelated user files.

Design B uses forest #103D36, emerald #146B59, light emerald #E8F3EF, background #F6F8FA, white surfaces, text #142B32, secondary #62736F and borders #DCE5E2. Apply ExamLedger branding, “Learn. Practice. Achieve.” and “Prepare with purpose. Perform with confidence.” through shared tokens/layouts. Build role-aware navigation and responsive, keyboard-accessible forms, tables and CBT controls. Match the supplied reference when it becomes available; do not substitute the cinematic design.

## Incremental implementation sequence and acceptance gates

0. Assessment and baseline: this document; further page-by-page/browser coverage remains required.
1. Foundation: Java 21 build, PostgreSQL/Flyway, health endpoint, fail-closed security, Compose and database integration tests.
2. Identity: registration, email verification, login/logout/reset, sessions and role tests; no hardcoded teacher access.
3. Multi-tenancy: teacher review/discovery, classrooms, invite codes and default manual approval; cross-tenant denial tests.
4. Examinations: import compatibility, immutable versions, scheduling, attempts, autosave, deadline enforcement, grading and recovery; race/retry tests.
5. Design B: public/student/teacher/admin workflows; accessibility and responsive/browser checks.
6. Resources: private uploads/download authorization, metadata, links, assignments and completion tracking.
7. Analytics/jobs: SQL-based metrics, CSV/Excel/PDF reports, notifications and durable leased workflows with retry tests.
8. Production: migration rehearsal, backup/restore, load/security checks, OpenAPI, CI and deployment runbooks.

Each task gets a focused commit with actual validation recorded. Push the migration branch; use reviewed pull requests before merging into the default branch. Do not claim unfinished features in commits or project documentation.

## Risks and dependencies

Java installed locally reports version 25; Java 21 and Maven tooling must be provided or containerized. Maven was not found on PATH. PostgreSQL/Docker availability remains to be checked. Separate master requirements, Design B HTML, production exports, mail configuration, object-storage choice and deployment target remain dependencies. No live data or secrets have been changed. Baseline lint/type checks are useful but do not prove runtime parity or production security.
