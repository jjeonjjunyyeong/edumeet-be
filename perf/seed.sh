#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

compose() { docker compose -f compose.yml "$@"; }

wait_for_app() {
    for _ in $(seq 1 90); do
        if [ "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:18080/actuator/health || true)" != "000" ]; then
            return
        fi
        sleep 2
    done
    echo "앱이 뜨지 않았다" >&2
    exit 1
}

start=$(date +%s)

compose down -v
compose up -d --build --wait
wait_for_app

compose exec -T -e MYSQL_PWD=edumeet mysql mysql -uedumeet edumeet < seed/seed.sql
k6 run seed/api-seed.js
compose exec -T -e MYSQL_PWD=edumeet mysql mysql -uedumeet -t edumeet < seed/row-counts.sql

mkdir -p dump
compose exec -T -e MYSQL_PWD=root mysql mysqldump -uroot --single-transaction --no-tablespaces edumeet | gzip > dump/seed.sql.gz

echo "$(( $(date +%s) - start ))초"
