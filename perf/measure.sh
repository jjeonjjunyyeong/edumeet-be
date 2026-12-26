#!/usr/bin/env bash
# 사용법: measure.sh [시나리오...]  예) measure.sh 2a 4c 8
# ROUNDS, SECONDS_PER_ROUND, WARMUP_SECONDS, STAGES로 조건을 바꿀 수 있다
set -euo pipefail

cd "$(dirname "$0")"

SCENARIOS=("$@")
if [ $# -eq 0 ]; then
    SCENARIOS=(1a 1b 2a 2b 2c 3 4a 4b 4c 5 6 8 9)
fi
MEASURE_SECONDS=${SECONDS_PER_ROUND:-60}
WARMUP_SECONDS=${WARMUP_SECONDS:-300}

single() { k6 run --quiet -e SCENARIO="$1" -e SECONDS="$2" k6/single.js; }

restore() {
    ./restore.sh >&2
    single "$1" "$WARMUP_SECONDS" > /dev/null
}

view_count() {
    docker compose -f compose.yml exec -T -e MYSQL_PWD=edumeet mysql \
        mysql -uedumeet -N edumeet -e 'SELECT `view` FROM board WHERE id = 1' | tr -d '\r'
}

# 파일의 한 열을 "중앙값 (최솟값~최댓값)"으로
spread() {
    cut -f "$2" "$1" | sort -g | awk '{ v[NR] = $1 }
        END { m = int((NR + 1) / 2); printf "%s (%s~%s)", NR % 2 ? v[m] : (v[m] + v[m + 1]) / 2, v[1], v[NR] }'
}

measure_single() {
    local out=result/$1.tsv
    : > "$out"
    for round in $(seq 1 "${ROUNDS:-5}"); do
        # 1a와 1b는 조회수를 바꾸므로 회차마다 복원한다
        if [ "$round" -eq 1 ] || [[ $1 == 1? ]]; then
            restore "$1"
        fi
        single "$1" "$MEASURE_SECONDS" >> "$out"
    done
    echo "$1: p50 $(spread "$out" 1) ms, p95 $(spread "$out" 2) ms, 처리량 $(spread "$out" 3) req/s, 오류 $(spread "$out" 4) %"
}

measure_load() {
    local out=result/8.tsv
    : > "$out"
    for _ in $(seq 1 "${ROUNDS:-3}"); do
        # 섞은 요청이 모두 JIT 워밍업을 거치게 한다
        ./restore.sh >&2
        k6 run --quiet -e STAGES=20 -e SECONDS="$WARMUP_SECONDS" k6/load.js > /dev/null
        k6 run --quiet ${STAGES:+-e STAGES="$STAGES"} -e SECONDS="$MEASURE_SECONDS" k6/load.js >> "$out"
    done
    local vus stage
    for vus in $(cut -f 1 "$out" | sort -nu); do
        stage=result/8-$vus.tsv
        awk -F '\t' -v vus="$vus" '$1 == vus' "$out" > "$stage"
        echo "8 ${vus}명: p50 $(spread "$stage" 2) ms, p95 $(spread "$stage" 3) ms, 처리량 $(spread "$stage" 4) req/s," \
            "오류 $(spread "$stage" 5) %, 커넥션 사용 최대 $(spread "$stage" 6), 대기 중앙값 $(spread "$stage" 7), 대기 최대 $(spread "$stage" 8)"
    done
}

measure_views() {
    local out=result/9.tsv before after
    : > "$out"
    for _ in $(seq 1 "${ROUNDS:-5}"); do
        restore 1a
        before=$(view_count)
        k6 run --quiet k6/view-count.js
        after=$(view_count)
        printf '%s\t%s\n' "$((after - before))" "$((1000 - after + before))" >> "$out"
    done
    echo "9: 늘어난 조회수 $(spread "$out" 1), 유실 $(spread "$out" 2)"
}

mkdir -p result
# 복원은 이미 있는 이미지로 앱을 띄우므로 현재 커밋을 먼저 빌드한다
docker compose -f compose.yml build app >&2
{
    echo "커밋 $(git describe --always --dirty), $(k6 version)"
    for scenario in "${SCENARIOS[@]}"; do
        case $scenario in
            8) measure_load ;;
            9) measure_views ;;
            *) measure_single "$scenario" ;;
        esac
    done
} | tee result/summary.txt
