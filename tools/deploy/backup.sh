#!/bin/sh
# Saves the database and uploaded files of a self-hosted install. Run from the repository root:
#   sh tools/deploy/backup.sh /path/to/backup-folder
set -eu
dir=${1:?Give a folder for the backup}
compose=${COMPOSE:-docker compose --env-file deploy/.env -f docker-compose.production.yml -f docker-compose.selfhost.yml}
mkdir -p "$dir"
chmod 700 "$dir"
# Written to a temporary name first, so a failed dump never looks like a good backup.
$compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot --single-transaction --routines --triggers czechpath' > "$dir/database.sql.part"
mv "$dir/database.sql.part" "$dir/database.sql"
$compose run --rm --no-deps -T --entrypoint tar backend -C /app/data -czf - . > "$dir/files.tar.gz"
echo "Backup written to $dir"
