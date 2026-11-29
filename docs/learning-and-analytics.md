# Learning and analytics milestone

Implemented APIs and screens cover teacher resource uploads and links, public/private/classroom visibility, approved-membership access, search, downloads, bookmarks and completion tracking. File metadata lives in PostgreSQL; bytes live in a configurable private local object directory (`examledger.storage-root`, default `./data/objects`). This local adapter is not an S3 integration. Back up both the database and object directory.

Uploads accept PDF, DOCX, PPTX, XLSX, PNG and JPEG up to 20 MB, with extension/header checks and server-generated keys. Files are served only through an authorized endpoint as attachments with `nosniff` and private cache headers. Office signature checks identify ZIP containers, not the validity or safety of every embedded document. Production content scanning, richer preview support and an external object-storage adapter remain pending.

Assignments support classroom creation, deadlines, one text submission per student, teacher-only submission review and feedback. Binary assignment submissions are not yet implemented.

Student analytics include subject averages, pass rates, chronological changes, topic accuracy and threshold-based revision suggestions. Teacher analytics include classroom results, question accuracy, pending/missed examinations and CSV export. Questions can include chapter/topic labels; legacy questions without labels appear as unmapped. CSV, Excel and PDF exports are implemented and tested. Richer charts and complete report pagination remain pending.

Notifications are created for enrollment/resource events. Scheduled examination reminders use database deduplication keys. Weekly in-app performance summaries run Monday at 09:00 UTC. Account emails use durable jobs with bounded retries; expired/consumed tokens are not sent. Mail transport requires configuration. Scheduled reminder/report deduplication is covered by PostgreSQL integration tests. SMTP and operational failure recovery need additional validation before production acceptance.

Read `examination-engine.md`, `identity-and-classrooms.md` and the test reports for the remaining cutover gates. This milestone does not migrate real Sheets records or establish production readiness.
