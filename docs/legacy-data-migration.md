# Legacy data migration

No real Google Sheets exports have been supplied. Do not disable the legacy deployment until a migration rehearsal and reconciliation have passed with the actual records.

Export `Students.csv`, `Mocks.csv`, `Sessions.csv` and `Results.csv` with the original header names into a private directory. Retain read-only, checksummed originals outside Git. Freeze writes for the final export; unsubmitted sessions block the utility rather than silently losing answers.

Provision and approve the destination teacher, then run:

```sh
python3 scripts/migration/prepare_legacy_import.py /private/path/to/exports \
  --teacher-id <approved-teacher-uuid> --output migration-output/rehearsal-1
```

The output directory must be empty. The tool does not connect to PostgreSQL or modify the source exports. It writes a validation report without record contents, and produces `import.sql` only if all records pass validation. The SQL contains personal data and is created with private file permissions. Never commit or share it publicly.

The generated transaction imports reset-required students, qualifications/subjects, batch classrooms, enrollment mappings, teacher-owned question banks, immutable question/examination snapshots, historical attempts, responses and original validated results. Legacy IDs map to destination UUIDs. Mocks assigned to multiple batches become classroom-specific examinations sharing their question versions. Unassigned drafts are retained in a dedicated classroom. Existing credential hashes, reset tokens and login sessions are intentionally not imported.

Duplicate records, orphaned references, unknown response keys, invalid question data, unsubmitted sessions and score/key discrepancies block the entire output. If current question keys no longer reproduce historical results, recover the historical question version and resolve the discrepancy before proceeding; do not overwrite the original historical score. Destination email/subject collisions abort the transaction and require an explicit mapping decision. Reapplying the same import fails rather than duplicating records.

Rehearse on a fresh database containing Flyway migrations and the approved destination teacher. Apply with `psql -v ON_ERROR_STOP=1 -f import.sql` using a private connection configuration. Verify counts, original identifiers, student histories, scores, access mappings and password resets. A second review must mark the migration run VERIFIED only after reconciliation. Restore/rollback must also be rehearsed before production cutover.

`python3 tests/migration_smoke.py` creates an isolated disposable database in the local Compose PostgreSQL container, imports synthetic fixtures, checks reset-required accounts/results/enrollments, rejects a duplicate import and drops only that temporary database. It does not validate your real exports. Historical session navigation/flags and unused legacy metadata remain in the retained original exports; they are not silently represented as migrated active attempts.
