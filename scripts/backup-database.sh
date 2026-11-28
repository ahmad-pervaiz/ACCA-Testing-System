#!/usr/bin/env bash
set -euo pipefail
umask 077
mkdir -p backups
backup_file="backups/examledger-$(date -u +%Y%m%dT%H%M%SZ).dump"
docker compose exec -T database pg_dump -U examledger -d examledger --format=custom > "$backup_file"
if [ ! -s "$backup_file" ]; then
  echo "Backup is empty; do not use it for recovery." >&2
  exit 1
fi
printf 'Backup created: %s\n' "$backup_file"
