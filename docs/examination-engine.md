# Examination engine milestone

The new Java API supports combined legacy JSON and separate answer arrays, server validation, draft creation/publication, classroom membership checks, immutable imported snapshots, scheduling windows, configurable attempt limits, examination/practice modes, autosave revisions, server deadlines, automatic timeout grading, idempotent submission and result history.

The new frontend routes are `/examinations` and `/attempts/[id]`. The CBT uses Zustand, server-restored responses, question navigation, review flags, a basic calculator and a browser-local scratchpad. Responses save after changes and periodically; submission grades persisted responses only. The UI must display save failures rather than imply offline answers were accepted. Scratchpad content is not graded.

## Import format

Original combined files remain accepted. Each question uses `question_number`, `question_text`, `marks`, and either legacy `option_a` through `option_d` or an `options` object keyed by option identifier. `type` defaults to `SINGLE_CHOICE`; supported types are `SINGLE_CHOICE`, `MULTIPLE_CHOICE`, `NUMERIC`, and `SHORT_TEXT`.

Answer records contain `question_number` and `answer` (or legacy `correct_option`), optional `explanation`, and optional `numeric_tolerance`. Separate `answers.json` can be an array or an object with an `answers` array. It must match question numbers exactly. Multiple-choice answers are arrays with no duplicate choices; scoring requires the exact set. Numeric scoring uses decimal arithmetic and a nonnegative tolerance. Short-text scoring trims surrounding whitespace and remains case-sensitive; it is not essay grading.

Restricted attempt DTOs omit keys and explanations. Practice results release review after submission. Examination results release review only after the teacher-specified explanation time; an absent release time keeps it restricted.

## Concurrency and timing

Beginning an attempt locks its examination row to enforce attempt limits and resume behavior. Saves lock the attempt and require its current revision. Submission locks the attempt and creates one result; retries return the same result. A scheduler selects expired attempts with `FOR UPDATE SKIP LOCKED` and grades saved responses. Late writes are refused even if the browser timer was changed or closed. A disconnected student's unsaved answers cannot be recovered by the server.

## Validation and remaining work

The backend suite includes combined/split import validation, grading edge cases, cross-student denial, duplicate submission, stale revision rejection, timeout submission and attempt limits. Full browser automation, concurrent load tests and loss-of-network journeys are still required. Historical Sheets import/cutover has not occurred. Existing Apps Script examination URLs remain available for continuity.

Reusable question selection, manual question editing, creating subsequent examination versions and teacher analytics are not implemented by this milestone. Current imported questions are stored in teacher-owned banks and snapshots, but the full bank/version-management UI remains pending. Question images from legacy imports are not yet supported by the new engine; do not cut over examinations containing images until this is addressed.
