#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

compose() { docker compose -f compose.yml "$@"; }

compose down -v
compose up -d --wait mysql redis
gunzip -c dump/seed.sql.gz | compose exec -T -e MYSQL_PWD=root mysql mysql -uroot edumeet
compose up -d app

for _ in $(seq 1 90); do
    if [ "$(curl -s -o /dev/null -w '%{http_code}' "${BASE_URL:-http://127.0.0.1:18080}/actuator/health" || true)" != "000" ]; then
        exit 0
    fi
    sleep 2
done
echo "앱이 뜨지 않았다" >&2
exit 1
