# Contributing to ExamLedger

Work in focused branches (`feature/`, `fix/`, `docs/`). The migration integration branch is `feature/examledger-migration`; the default branch remains the legacy application until cutover is validated. Use pull requests for review and merge; do not force-push shared branches.

Keep each commit reviewable and describe what it actually changes: `feat: add classroom enrollment approval`, `fix: reject answers after the deadline`, or `test: cover repeat examination submission`. Do not fabricate activity or claim unfinished functionality.

Run frontend lint/type/build checks and relevant regression tests. Backend changes require Java 21 and `mvn -f backend/pom.xml verify`; integration changes also require PostgreSQL migration and authorization checks. Record real results and limitations in the pull request.

Never commit credentials, student data, local environment files, database exports or build output. Make schema changes with new Flyway migrations; do not edit migrations already deployed. Include rollout/rollback instructions for data changes. Fixes affecting access control need cross-user and cross-teacher tests.

Repository branch protections and required checks should be enabled in GitHub settings after the workflows have run. Files in this repository do not configure those settings automatically.
