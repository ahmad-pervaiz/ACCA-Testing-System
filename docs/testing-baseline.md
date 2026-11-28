# Legacy application test baseline

Validated on 2026-11-28 before the ExamLedger implementation.

| Check | Result |
| --- | --- |
| `npm run lint` | Passed, including new test files |
| `npx tsc --noEmit` | Passed |
| `npm run build -- --webpack` | Passed with network access; all routes compiled |
| `node tests/legacy-exam.test.mjs` | 11 passed, 3 explicit TODO security cases |
| `node tests/local-smoke.mjs` | 15 HTTP status/redirect checks passed |
| Default Turbopack build | Blocked by local process/port permission failure; not a pass |

Run the HTTP tests with the application listening at 127.0.0.1:3000:

```sh
npm run dev -- --hostname 127.0.0.1 --port 3000 --webpack
node tests/local-smoke.mjs
```

The legacy suite executes actual Apps Script functions in a Node VM with in-memory storage replacements. It covers weighted grading, correct/wrong/blank/mixed answers, unknown question IDs, invalid options, client score distrust, key/explanation omission, repeat submission, save guards and completed-exam rejection. It does not simulate Google locking or establish concurrency correctness.

The HTTP suite checks six public pages, eight unauthenticated protected routes and a missing page. HTTP 200 does not establish visual correctness or interactive behavior.

Unverified: real registration/login/reset email delivery, authenticated dashboards, upload/edit/publish/archive/delete flows, browser answer selection/navigation/flags, refresh recovery, autosave failures, timeout submission, result history, accessibility, mobile layouts and concurrent requests. No browser automation package/tool was available in the inspected environment. No live Google Sheets mutations were performed.

Known security acceptance gaps remain explicit TODOs: authenticated identity at the public Apps Script boundary, deadline enforcement, and requiring an existing attempt before submission. See migration-assessment.md. These must be resolved before production acceptance; TODO entries are not passed security tests.

This localhost preview is the existing ACCA application, not the future ExamLedger platform.
