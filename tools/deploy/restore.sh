#!/bin/sh
# Replaces the database and uploaded files with a backup made by backup.sh. This overwrites current data.
#   sh tools/deploy/restore.sh /path/to/backup-folder
set -eu
dir=${1:?Give the backup folder}
compose=${COMPOSE:-docker compose --env-file deploy/.env -f docker-compose.production.yml -f docker-compose.selfhost.yml}
test -s "$dir/database.sql"
test -s "$dir/files.tar.gz"
$compose stop web backend
$compose exec -T mysql sh -c 'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; mysql -uroot -e "DROP DATABASE czechpath; CREATE DATABASE czechpath CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci" && mysql -uroot czechpath' < "$dir/database.sql"
$compose run --rm --no-deps -T --entrypoint tar backend -C /app/data -xzf - < "$dir/files.tar.gz"
$compose up -d
echo "Restored from $dir"
