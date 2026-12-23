#!/bin/bash
# Disposable normal-profile deployment, with a self-signed certificate for this drill only.
set -euo pipefail
umask 077
repo=$(cd "$(dirname "$0")/.." && pwd)
tmp=$(mktemp -d /tmp/campus-pilot-deploy.XXXXXX)
project="campus-pilot-drill-$$"
compose=(docker compose -p "$project" -f "$repo/ops/pilot/compose.yaml")
cleanup() {
  docker rm -f "${project}-client-a" "${project}-client-b" >/dev/null 2>&1 || true
  "${compose[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT
export SHUTTLE_DB_ROOT_PASSWORD=$(openssl rand -hex 24)
export SHUTTLE_MIGRATION_PASSWORD=$(openssl rand -hex 24)
export SHUTTLE_DB_PASSWORD=$(openssl rand -hex 24)
export SHUTTLE_BOOTSTRAP_USERNAME=pilot-dispatcher SHUTTLE_BOOTSTRAP_PASSWORD=$(openssl rand -hex 24)
export SHUTTLE_TLS_DIR="$tmp"
export SHUTTLE_EDGE_PORT=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
export SHUTTLE_WEB_ORIGIN="https://localhost:$SHUTTLE_EDGE_PORT"
openssl req -x509 -newkey rsa:2048 -nodes -keyout "$tmp/tls.key" -out "$tmp/tls.crt" \
  -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost >/dev/null 2>&1
"${compose[@]}" -f "$repo/ops/pilot/migrate.yaml" -f "$repo/ops/pilot/bootstrap.yaml" up -d --build --wait web
# Remove bootstrap and migration credentials from the application container.
"${compose[@]}" up -d --wait web edge
python3 - <<'PY'
import json, os, ssl, time, urllib.request, urllib.error
base=os.environ["SHUTTLE_WEB_ORIGIN"]
context=ssl.create_default_context(cafile=os.environ["SHUTTLE_TLS_DIR"] + "/tls.crt")
def request(path, data=None):
    req=urllib.request.Request(base+path, headers={"Content-Type":"application/json"},
        data=None if data is None else json.dumps(data).encode())
    with urllib.request.urlopen(req, context=context, timeout=15) as response:
        return json.loads(response.read() or b"null")
for attempt in range(30):
    try:
        assert request("/api/ready")["status"] == "ready"
        break
    except (urllib.error.URLError, AssertionError):
        if attempt == 29: raise
        time.sleep(1)
login=request("/api/login", {"username":os.environ["SHUTTLE_BOOTSTRAP_USERNAME"],
    "password":os.environ["SHUTTLE_BOOTSTRAP_PASSWORD"]})
assert login["account"]["role"] == "DISPATCHER"
try: request("/api/metrics")
except urllib.error.HTTPError as error: assert error.code == 403
else: raise AssertionError("Metrics exposed at edge")
print("TLS edge, normal profile, bootstrap and restricted metrics verified.")
PY
if "${compose[@]}" exec -T db sh -c 'MYSQL_PWD="$MYSQL_RUNTIME_PASSWORD" mysql -ushuttle_runtime shuttle -e "CREATE TABLE forbidden_test (id INT)"' >/dev/null 2>&1; then
  echo "Runtime database user has unexpected DDL privileges" >&2; exit 1
fi
dbid=$("${compose[@]}" ps -q db)
[ "$(docker inspect -f '{{len .HostConfig.PortBindings}}' "$dbid")" = 0 ]
echo "Database port isolation and runtime DDL restriction verified."

# Verify certificate hostname validation and readiness through a database interruption.
if curl -fsS --max-time 15 --cacert "$tmp/tls.crt" \
    "https://127.0.0.1:$SHUTTLE_EDGE_PORT/api/ready" >/dev/null 2>&1; then
  echo "A mismatched TLS hostname was unexpectedly accepted" >&2; exit 1
else
  [ "$?" -eq 60 ] || { echo "Hostname check failed for an unrelated reason" >&2; exit 1; }
fi
"${compose[@]}" stop db
unavailable=false
for attempt in $(seq 1 12); do
  status=$(curl -sS --max-time 20 --cacert "$tmp/tls.crt" -o /dev/null -w '%{http_code}' "$SHUTTLE_WEB_ORIGIN/api/ready" || true)
  if [ "$status" = 503 ]; then unavailable=true; break; fi
  sleep 1
done
[ "$unavailable" = true ] || { echo "Database outage did not mark API unready" >&2; exit 1; }
"${compose[@]}" up -d --wait db
"${compose[@]}" up -d --no-deps --force-recreate --wait web
ready=false
for attempt in $(seq 1 30); do
  if curl -fsS --max-time 20 --cacert "$tmp/tls.crt" "$SHUTTLE_WEB_ORIGIN/api/ready" >/dev/null 2>&1; then ready=true; break; fi
  sleep 1
done
[ "$ready" = true ] || { echo "Readiness did not recover" >&2; exit 1; }
echo "TLS hostname rejection, database outage, recovery and web replacement verified."

# Two distinct clients on the edge network exercise the complete proxy chain.
image='nginx:1.30.7-alpine@sha256:caf4e1e032a20f9c3c5e28fc7f25ffd768ad8677b4975c54193075997b3a97e3'
for client in a b; do
  docker run -d --name "${project}-client-${client}" --network "${project}_edge" "$image" sleep 600 >/dev/null
done
check_login() {
  docker exec "${project}-client-$1" sh -c '
    wget --no-check-certificate -S -O /dev/null \
      --header "Content-Type: application/json" --header "X-Forwarded-For: $1" \
      --post-data "{\"username\":\"missing-synthetic-user\",\"password\":\"synthetic-invalid-password\"}" \
      https://edge:8443/api/login 2>&1 || true
  ' sh "$2" | grep -E 'HTTP/[0-9.]+ [0-9]{3}' | tail -1
}
for attempt in $(seq 1 30); do
  check_login a "192.0.2.$attempt" | grep -q ' 401'
done
check_login a 192.0.2.99 | grep -q ' 429'
check_login b 192.0.2.99 | grep -q ' 401'
echo "Independent client limits and spoofed forwarding headers verified."
