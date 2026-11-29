# Security reporting and deployment status

ExamLedger is undergoing migration and is not yet approved for production cutover. Report vulnerabilities privately through the repository's GitHub security reporting feature when available. Do not place passwords, tokens, student records, live invitation codes or private documents in public issues.

Security-sensitive changes need authorization-boundary tests and a documented rollout. Legacy Apps Script routes remain available until real-data reconciliation and replacement acceptance are complete; their known limitations are documented in `docs/migration-assessment.md`.

Before production, verify HTTPS/secure cookies, SMTP configuration, database/object-storage access, restore procedures, rate limiting, session revocation, dependency updates and cross-tenant access. Never expose the development Mailpit inbox publicly.
