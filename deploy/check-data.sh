#!/bin/sh
set -eu
cd "$(dirname "$0")"
compose() {
    if [ -w /var/run/docker.sock ]; then
        docker compose "$@"
    else
        sudo docker compose "$@"
    fi
}
compose ps
mysql_query() {
    compose exec -T mysql sh -ec '
        export MYSQL_PWD="$MYSQL_PASSWORD"
        exec mysql --default-character-set=utf8mb4 -h127.0.0.1 -u"$MYSQL_USER" -BN "$MYSQL_DATABASE"
    '
}
counts=$(mysql_query <<'SQL'
SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE();
SELECT COUNT(*) FROM information_schema.referential_constraints WHERE constraint_schema=DATABASE();
SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='clean_task' AND column_name='version';
SELECT COUNT(*) FROM permission WHERE perm_key='clean:staff:manage';
SQL
)
[ "$counts" = "$(printf '26\n36\n1\n1')" ] || { echo 'Unexpected schema or permissions' >&2; exit 1; }
issues=$(mysql_query < ../docs/check-inventory.sql)
[ -z "$issues" ] || { echo 'Inventory needs review' >&2; exit 1; }
echo 'MySQL OK - 26 tables, 36 foreign keys, staff permission and inventory checked'
# Compose forwards stdin even with -T. PING needs no terminal input.
reply=$(compose exec -T redis redis-cli -n 2 ping </dev/null)
[ "$reply" = PONG ] || { echo 'Redis check failed' >&2; exit 1; }
echo 'Redis OK - DB 2 PONG'
