# Identity and classroom milestone

Implemented in Spring Boot: student/teacher registration, BCrypt hashing, email verification, login with session-ID rotation, database-backed sessions, CSRF token endpoint, logout, single-use password reset tokens, session revocation on password reset, and bounded per-IP authentication throttling.

Teacher verification, public subject-filtered discovery, administrator subject creation, verified-teacher classrooms, hashed invitation codes, invitation rotation, manual enrollment by default, optional auto-enrollment, teacher approval/rejection, notifications and audit records are implemented. Ownership checks are repeated in feature operations; cross-teacher access is denied.

Frontend routes `/login`, `/register`, `/forgot-password`, `/reset-password`, `/verify-email`, `/dashboard` and `/teachers` use the Java API through same-origin `/api` rewrites. Legacy student/teacher/examination routes remain available through `/legacy`; their users/data have not been migrated. Do not confuse a new PostgreSQL account with an existing Sheets account.

## Local email and administrators

Configure SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD, SMTP_AUTH, SMTP_STARTTLS, MAIL_FROM and PUBLIC_APP_URL for your mail provider. Set MAIL_ENABLED=true to enable delivery. By default delivery is disabled: account emails remain private pending database jobs, so new registrations cannot verify until delivery is configured. Tokens expire after 30 minutes. The worker retries failures five times; delivery is at-least-once, so a crash after SMTP acceptance may produce a duplicate email. Secrets/token values must never be logged or returned from public APIs.

Provision the initial administrator once with BOOTSTRAP_ADMIN=true, ADMIN_EMAIL and ADMIN_PASSWORD supplied through the environment. This requires a new email and a strong password. Turn bootstrap off and remove the bootstrap password after the first successful start. Public registration cannot create administrators. There is no default administrator password.

Passwords require at least 12 characters and at most 72 UTF-8 bytes. Authentication throttling is local to one application instance; configure a shared edge limit before scaling horizontally. SMTP delivery, full browser journeys and multi-instance behavior are not yet verified.

## Validation

On November 28–29, 2026, 20 Java tests passed against local PostgreSQL 17: five security-policy tests, three Flyway/database tests, eight identity tests and four classroom tests. Coverage includes expired/reused tokens, unverified login denial, CSRF, teacher verification requirements, default manual enrollment, invitation rotation and cross-teacher denials. These tests do not constitute full production acceptance.
