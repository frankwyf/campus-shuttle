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
# Build the published baseline from its immutable tag on the same runner.
mkdir "$tmp/baseline"
git -C "$repo" archive v0.6.0 server | tar -x -C "$tmp/baseline"
(cd "$tmp/baseline/server" && bash "$repo/scripts/retry-maven.sh" -B -ntp -DskipTests package > "$tmp/baseline-build.log" 2>&1) ||
  { tail -20 "$tmp/baseline-build.log"; exit 1; }
baseline="$tmp/baseline/server/target/campus-shuttle-api-0.6.0.jar"
start_api() {
  local artifact=$1
  if [ "$artifact" = "$baseline" ]; then
    SPRING_FLYWAY_ENABLED=false java -Xms512m -Xmx1024m -jar "$artifact" --server.address=127.0.0.1 "--server.port=$port" > "$tmp/api.log" 2>&1 &
  else
    java -Xms512m -Xmx1024m -jar "$artifact" --server.address=127.0.0.1 "--server.port=$port" > "$tmp/api.log" 2>&1 &
  fi
  pid=$!
  local ready=false
  for i in $(seq 1 90); do
    if curl -fsS "$BENCH_BASE/ready" >/dev/null 2>&1; then ready=true; break; fi
    kill -0 "$pid" 2>/dev/null || { tail -15 "$tmp/api.log"; return 1; }
    sleep 1
  done
  [ "$ready" = true ]
}
stop_api() { kill "$pid"; wait "$pid" || true; pid=; }
start_api "$jar"
sql() { docker exec "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot shuttle -N -e "$1"' sh "$1"; }
{
  echo "Synthetic seed 42, MySQL 8.4, single JVM, 4/8/16 workers, two passes"
  echo "JVM heap: -Xms512m -Xmx1024m; warmup: 16 queries, 4 workers per version"
  uname -smr
  java -version 2>&1
  sql "SELECT VERSION()"
} > "$output/environment.txt"
for scenario in dense cross-day; do
  python3 "$repo/scripts/seed-planner-benchmark.py" --confirm-synthetic --scenario "$scenario" > "$tmp/seed.sql"
  docker exec -i "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot shuttle' < "$tmp/seed.sql"
  # Add synthetic cancellations and occupied seats to exercise the real query predicates.
  sql "INSERT INTO trip_cancellations(trip_id,actor_id,reason,created_at) SELECT id,'dispatcher','Synthetic',UNIX_TIMESTAMP() FROM trips WHERE id LIKE 'bench-t%' ORDER BY id LIMIT 50;
       INSERT INTO bookings(id,account_id,trip_id,seat_number,booking_state,request_key)
       SELECT CONCAT('bench-b',id),'passenger',id,1,'CONFIRMED',CONCAT('bench-k',id) FROM trips
       WHERE id LIKE 'bench-t%' AND id NOT IN (SELECT trip_id FROM trip_cancellations) ORDER BY id LIMIT 100;
       INSERT INTO seat_claims(trip_id,seat_number,booking_id) SELECT trip_id,seat_number,id FROM bookings WHERE id LIKE 'bench-b%';"
  docker exec -i "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot shuttle -N' < "$repo/scripts/benchmark-planner-plans.sql" > "$output/$scenario-explain.txt"
  python3 "$repo/scripts/benchmark-list.py" > "$output/$scenario-list.json"
  # Compare read-only queries against the same seeded database and departure.
  # Restart each version sequentially to keep the JVM resource budget equal.
  departure=$(date +%s)
  stop_api
  for version in baseline candidate; do
    if [ "$version" = baseline ]; then start_api "$baseline"; else start_api "$jar"; fi
    python3 "$repo/scripts/benchmark-http.py" --base "$BENCH_BASE" --workers 4 --queries 16 \
      --passes 1 --departure-epoch "$departure" > /dev/null
    python3 "$repo/scripts/benchmark-metrics.py" > "$output/$scenario-$version-metrics-before.json"
    for workers in 4 8 16; do
      python3 "$repo/scripts/benchmark-http.py" --base "$BENCH_BASE" --workers "$workers" --queries 64 \
        --passes 2 --departure-epoch "$departure" > "$output/$scenario-$version-$workers.jsonl"
    done
    python3 "$repo/scripts/benchmark-metrics.py" > "$output/$scenario-$version-metrics-after.json"
    if [ "$version" = baseline ]; then stop_api; fi
  done
  # Count server-wide SQL statements around the synthetic goal and preview workload.
  sql "SHOW GLOBAL STATUS LIKE 'Questions'" > "$output/$scenario-goal-sql-before.txt"
  python3 "$repo/scripts/benchmark-goals.py" --confirm-synthetic > "$output/$scenario-goals.jsonl"
  sql "SHOW GLOBAL STATUS LIKE 'Questions'" > "$output/$scenario-goal-sql-after.txt"
  # Remove only the uniquely named synthetic trips created by the benchmark.
  sql "DELETE FROM bookings WHERE trip_id IN (SELECT id FROM trips WHERE vehicle='Synthetic goal benchmark');
       DELETE FROM trip_cancellations WHERE trip_id IN (SELECT id FROM trips WHERE vehicle='Synthetic goal benchmark');
       DELETE FROM trips WHERE vehicle='Synthetic goal benchmark';"
  for workers in 4 8 16; do
    python3 "$repo/scripts/benchmark-import-fixture.py" "$scenario-$workers" > "$tmp/import.csv"
    python3 "$repo/scripts/benchmark-http.py" --base "$BENCH_BASE" --workers "$workers" --queries 64 --passes 2 \
      --import-csv "$tmp/import.csv" > "$output/$scenario-$workers.jsonl"
  done
  docker stats --no-stream --format '{{.MemUsage}}' "$name" > "$output/$scenario-mysql-memory.txt"
  if command -v jcmd >/dev/null; then jcmd "$pid" GC.heap_info > "$output/$scenario-jvm-memory.txt" 2>&1 || true; fi
  sql "DELETE FROM seat_claims WHERE booking_id LIKE 'bench-b%'; DELETE FROM bookings WHERE id LIKE 'bench-b%';
       DELETE FROM trip_cancellations WHERE trip_id LIKE 'bench-t%';
       DELETE FROM trips WHERE id LIKE 'bench-t%'; DELETE FROM stops WHERE id LIKE 'bench-s%';"
done
echo "Synthetic MySQL benchmark results written to $output"
