# Database backup and restore

Run `./scripts/backup-database.sh` from the repository root. The custom-format PostgreSQL dump includes Flyway history, accounts, sessions and application data. Backups are private and ignored by Git. Encrypt and copy them to independent storage with restricted access and a documented retention policy. A database backup does not include uploaded objects; back up private object storage separately.

To rehearse recovery, create an isolated PostgreSQL instance/database and use `pg_restore --exit-on-error --no-owner --dbname=<isolated connection> <dump>`. Do not use a production destination or `--clean` for a rehearsal. Verify table counts, constraints, Flyway history, representative examination results and object references before declaring the backup usable. A successful dump alone is not a tested restore.

For an actual rollback, stop application writes first, record the incident/cutover time, restore into a fresh database, validate it, then change the application connection. Keep the original database until reconciliation finishes. Revoke restored sessions before reopening access where appropriate. Database rollback cannot reverse already-sent email or other external side effects.
