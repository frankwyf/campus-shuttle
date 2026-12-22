#!/bin/bash
# Benchmarks only a disposable database. Output contains aggregate synthetic measurements.
set -euo pipefail
umask 077
repo=$(cd "$(dirname "$0")/.." && pwd)
jar=${1:?Pass the candidate JAR}
output=${2:?Pass an output directory}
mkdir -p "$output"
tmp=$(mktemp -d /tmp/campus-benchmark.XXXXXX)
name="campus-benchmark-$$"
pid=
cleanup() {
  [ -z "$pid" ] || kill "$pid" 2>/dev/null || true
  docker rm -f "$name" >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT
export MYSQL_ROOT_PASSWORD=$(openssl rand -hex 24) MYSQL_PASSWORD=$(openssl rand -hex 24)
docker run --rm -d --name "$name" -e MYSQL_ROOT_PASSWORD -e MYSQL_PASSWORD -e MYSQL_USER=shuttle -e MYSQL_DATABASE=shuttle \
  -p 127.0.0.1::3306 mysql:8.4@sha256:2eefa37102820b382a2655dd5f0d3c237dc9e7101881cf8606f0552b134676ac >/dev/null
ready=false
for i in $(seq 1 90); do
  if docker exec "$name" sh -c 'mysqladmin ping -h 127.0.0.1 -uroot -p"$MYSQL_ROOT_PASSWORD" --silent' >/dev/null 2>&1; then ready=true; break; fi
  sleep 1
done
[ "$ready" = true ] || { echo "MySQL readiness timed out"; exit 1; }
dbport=$(docker port "$name" 3306/tcp | sed 's/.*://')
port=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
export SHUTTLE_DB_USER=shuttle SHUTTLE_DB_PASSWORD="$MYSQL_PASSWORD" SPRING_PROFILES_ACTIVE=demo
export SHUTTLE_DB_URL="jdbc:mysql://127.0.0.1:$dbport/shuttle?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC"
export SHUTTLE_DEMO_PASSWORD=synthetic-benchmark-password SHUTTLE_BENCH_PASSWORD=synthetic-benchmark-password
export BENCH_BASE="http://127.0.0.1:$port/api"
java -jar "$jar" --server.address=127.0.0.1 "--server.port=$port" > "$tmp/api.log" 2>&1 & pid=$!
ready=false
for i in $(seq 1 90); do
  if curl -fsS "$BENCH_BASE/ready" >/dev/null 2>&1; then ready=true; break; fi
  kill -0 "$pid" 2>/dev/null || { tail -15 "$tmp/api.log"; exit 1; }
  sleep 1
done
[ "$ready" = true ] || exit 1
sql() { docker exec "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot shuttle -N -e "$1"' sh "$1"; }
{
  echo "Synthetic seed 42, MySQL 8.4, single JVM, 4 and 16 workers"
  uname -smr
  java -version 2>&1
  sql "SELECT VERSION()"
} > "$output/environment.txt"
for scenario in dense cross-day; do
  python3 "$repo/scripts/seed-planner-benchmark.py" --confirm-synthetic --scenario "$scenario" > "$tmp/seed.sql"
  docker exec -i "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot shuttle' < "$tmp/seed.sql"
  sql "EXPLAIN SELECT id FROM trips WHERE departure>=UNIX_TIMESTAMP() AND departure<=UNIX_TIMESTAMP()+172800 ORDER BY departure,id LIMIT 20001" > "$output/$scenario-explain.txt"
  for workers in 4 16; do
    python3 "$repo/scripts/benchmark-import-fixture.py" "$scenario-$workers" > "$tmp/import.csv"
    python3 "$repo/scripts/benchmark-http.py" --base "$BENCH_BASE" --workers "$workers" --queries 64 --passes 1 \
      --import-csv "$tmp/import.csv" > "$output/$scenario-$workers.jsonl"
  done
  docker stats --no-stream --format '{{.MemUsage}}' "$name" > "$output/$scenario-mysql-memory.txt"
  if command -v jcmd >/dev/null; then jcmd "$pid" GC.heap_info > "$output/$scenario-jvm-memory.txt" 2>&1 || true; fi
  sql "DELETE FROM trips WHERE id LIKE 'bench-t%'; DELETE FROM stops WHERE id LIKE 'bench-s%';"
done
echo "Synthetic MySQL benchmark results written to $output"
