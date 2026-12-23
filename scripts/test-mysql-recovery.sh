#!/bin/bash
# Run only against a disposable, uniquely named MySQL container.
set -euo pipefail
umask 077
repo=$(cd "$(dirname "$0")/.." && pwd)
candidate=${1:?Pass the absolute candidate JAR path}
tmp=$(mktemp -d /tmp/campus-mysql-recovery.XXXXXX)
name="campus-mysql-drill-$$"
pid=
cleanup() {
  [ -z "$pid" ] || kill "$pid" 2>/dev/null || true
  docker rm -f "$name" >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT
export MYSQL_ROOT_PASSWORD=$(openssl rand -hex 24) MYSQL_PASSWORD=$(openssl rand -hex 24)
docker run --rm -d --name "$name" -e MYSQL_ROOT_PASSWORD -e MYSQL_PASSWORD -e MYSQL_USER=shuttle_migrate -e MYSQL_DATABASE=shuttle \
  -p 127.0.0.1::3306 mysql:8.4@sha256:2eefa37102820b382a2655dd5f0d3c237dc9e7101881cf8606f0552b134676ac >/dev/null
dbport=$(docker port "$name" 3306/tcp | sed 's/.*://')
[[ "$dbport" =~ ^[0-9]+$ ]] || { echo "Invalid MySQL host port" >&2; exit 1; }
ready=false
for i in $(seq 1 90); do
  # Check authenticated SQL and the host mapping. mysqladmin ping can succeed
  # even when authentication fails, and it does not test the mapped port.
  if docker exec "$name" sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -h 127.0.0.1 -ushuttle_migrate shuttle -Nse "SELECT 1"' >/dev/null 2>&1 &&
     python3 - "$dbport" <<'PYPROBE'
import socket, sys
try:
    with socket.create_connection(("127.0.0.1", int(sys.argv[1])), timeout=2) as sock:
        header = sock.makefile("rb").read(5)
        if len(header) != 5 or header[4] != 10:
            raise OSError("No MySQL handshake")
except OSError:
    sys.exit(1)
PYPROBE
  then ready=true; break; fi
  sleep 1
done
[ "$ready" = true ] || { echo "MySQL did not become ready" >&2; exit 1; }
mkdir "$tmp/old"
git -C "$repo" archive v0.6.0 server | tar -x -C "$tmp/old"
(cd "$tmp/old/server" && bash "$repo/scripts/retry-maven.sh" -B -ntp -DskipTests package > "$tmp/build.log" 2>&1) ||
  { tail -15 "$tmp/build.log"; exit 1; }
old="$tmp/old/server/target/campus-shuttle-api-0.6.0.jar"
export RECOVERY_DIR="$tmp" SHUTTLE_DRILL_PASSWORD=synthetic-recovery-password
export SHUTTLE_RUNTIME_PASSWORD=$(openssl rand -hex 24)
export SHUTTLE_DB_USER=shuttle_migrate SHUTTLE_DB_PASSWORD="$MYSQL_PASSWORD"
export SHUTTLE_BOOTSTRAP_USERNAME=drill-dispatcher SHUTTLE_BOOTSTRAP_PASSWORD="$SHUTTLE_DRILL_PASSWORD"
export RECOVERY_PORT=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
set_database() {
  database=$1
  export SHUTTLE_DB_URL="jdbc:mysql://127.0.0.1:$dbport/$1?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC"
}
start_api() {
  PORT="$RECOVERY_PORT" java -jar "$1" --server.address=127.0.0.1 > "$tmp/api.log" 2>&1 & pid=$!
  for i in $(seq 1 90); do
    if curl -fsS "http://127.0.0.1:$RECOVERY_PORT/api/ready" >/dev/null 2>&1; then return; fi
    kill -0 "$pid" 2>/dev/null || { show_api_error; return 1; }
    sleep 1
  done
  echo "API readiness timed out" >&2; show_api_error; return 1
}
show_api_error() {
  tail -120 "$tmp/api.log" | python3 -c '
import os, sys
text = sys.stdin.read()
for key in ("MYSQL_ROOT_PASSWORD", "MYSQL_PASSWORD", "SHUTTLE_DB_PASSWORD", "SHUTTLE_RUNTIME_PASSWORD", "SHUTTLE_BOOTSTRAP_PASSWORD"):
    value = os.environ.get(key)
    if value:
        text = text.replace(value, "[redacted]")
sys.stderr.write(text)'
}
stop_api() { kill "$pid"; wait "$pid" || true; pid=; }
sql() { docker exec "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -e "$1"' sh "$1"; }
sql "CREATE USER 'shuttle_runtime'@'%' IDENTIFIED BY '$SHUTTLE_RUNTIME_PASSWORD'; GRANT SELECT,INSERT,UPDATE,DELETE ON shuttle.* TO 'shuttle_runtime'@'%';"
set_database shuttle
start_api "$old"
stop_api
unset SHUTTLE_BOOTSTRAP_USERNAME SHUTTLE_BOOTSTRAP_PASSWORD
runtime() {
  export SHUTTLE_DB_USER=shuttle_runtime SHUTTLE_DB_PASSWORD="$SHUTTLE_RUNTIME_PASSWORD" SPRING_FLYWAY_ENABLED=false
}
migrate() {
  export SHUTTLE_DB_USER=shuttle_migrate SHUTTLE_DB_PASSWORD="$MYSQL_PASSWORD" SPRING_FLYWAY_ENABLED=true
}
runtime
start_api "$old"
python3 "$repo/scripts/recovery-scenario.py" seed
stop_api
cutoff=$(date +%s)
echo "Backup cutoff epoch: $cutoff. Writes are stopped for this drill."
docker exec "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump --single-transaction --no-tablespaces -uroot shuttle' > "$tmp/backup.sql" 2>/dev/null
sql "CREATE DATABASE recovered; GRANT ALL ON recovered.* TO 'shuttle_migrate'@'%'; GRANT SELECT,INSERT,UPDATE,DELETE ON recovered.* TO 'shuttle_runtime'@'%';"
start=$cutoff
docker exec -i "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot recovered' < "$tmp/backup.sql"
sql "DELETE FROM recovered.sessions"
set_database recovered
migrate
start_api "$candidate"
stop_api
runtime
start_api "$candidate"
echo "Restore and migration readiness: $(($(date +%s)-start)) seconds"
python3 "$repo/scripts/recovery-scenario.py" candidate
[ "$(sql "SELECT COUNT(*) FROM recovered.audit_events WHERE event_type IN ('BOOKED','BOARDED','TRIP_CANCELLED','ACCOUNT_DISABLED')")" -ge 5 ]
python3 "$repo/scripts/recovery-scenario.py" draft-seed
stop_api
# Restore a second isolated copy containing V12 draft progress.
docker exec "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump --single-transaction --no-tablespaces -uroot recovered' > "$tmp/candidate.sql" 2>/dev/null
sql "CREATE DATABASE draft_recovery; GRANT SELECT,INSERT,UPDATE,DELETE ON draft_recovery.* TO 'shuttle_runtime'@'%';"
docker exec -i "$name" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot draft_recovery' < "$tmp/candidate.sql"
sql "DELETE FROM draft_recovery.sessions;"
set_database draft_recovery
start_api "$candidate"
python3 "$repo/scripts/recovery-scenario.py" draft-restore
stop_api
start_api "$candidate"
python3 "$repo/scripts/recovery-scenario.py" draft-restart
stop_api
set_database recovered
# v0.6.0 already separates public categories from restricted notes.
sql "DELETE FROM recovered.sessions;"
start_api "$old"
python3 "$repo/scripts/recovery-scenario.py" rollback
stop_api
