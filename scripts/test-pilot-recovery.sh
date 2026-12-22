#!/bin/bash
# Isolated H2 recovery and rollback drill. Requires Java 21, Maven and the v0.3.0 tag.
set -euo pipefail
repo=$(cd "$(dirname "$0")/.." && pwd)
candidate=${1:?Pass the absolute path of the candidate API JAR}
tmp=$(mktemp -d /tmp/campus-pilot-recovery.XXXXXX)
dbpid= oldpid= newpid= started=
cleanup() {
  for pid in "$started" "$dbpid"; do [ -z "$pid" ] || kill "$pid" 2>/dev/null || true; done
  rm -rf "$tmp"
}
trap cleanup EXIT
python3 - <<'PY'
import socket
for port in (19093,18087,18088):
    with socket.socket() as sock: sock.bind(("127.0.0.1", port))
PY
jar tf "$candidate" > "$tmp/jar-list"
h2entry=$(grep '^BOOT-INF/lib/h2-.*\.jar$' "$tmp/jar-list" | head -1)
unzip -p "$candidate" "$h2entry" > "$tmp/h2.jar"
mkdir "$tmp/old"
git -C "$repo" archive v0.3.0 server | tar -x -C "$tmp/old"
(cd "$tmp/old/server" && bash "$repo/scripts/retry-maven.sh" -B -ntp -DskipTests package > "$tmp/build.log" 2>&1) || { tail -20 "$tmp/build.log"; exit 1; }
java -cp "$tmp/h2.jar" org.h2.tools.Server -tcp -tcpPort 19093 -ifNotExists > "$tmp/h2.log" 2>&1 & dbpid=$!
sleep 2
export SHUTTLE_DEMO_PASSWORD=synthetic-pilot-recovery-password
base='jdbc:h2:tcp://127.0.0.1:19093/mem:'
suffix=';MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1'
oldurl="${base}original${suffix}"
newurl="${base}restored${suffix}"
start_api() {
  local jar=$1 url=$2 port=$3 log=$4
  java -jar "$jar" --spring.profiles.active=demo "--spring.datasource.url=$url" --spring.datasource.username=sa --spring.datasource.password= --server.address=127.0.0.1 "--server.port=$port" > "$log" 2>&1 &
  started=$!
  for i in $(seq 1 90); do
    if curl -fsS "http://127.0.0.1:$port/api/ready" >/dev/null 2>&1 &&
       curl -fsS -H 'Content-Type: application/json' \
         --data "{\"username\":\"dispatcher\",\"password\":\"$SHUTTLE_DEMO_PASSWORD\"}" \
         "http://127.0.0.1:$port/api/login" >/dev/null 2>&1; then return; fi
    kill -0 "$started" 2>/dev/null || { tail -20 "$log"; return 1; }
    sleep 1
  done
  return 1
}
start_api "$tmp/old/server/target/campus-shuttle-api-0.3.0.jar" "$oldurl" 18087 "$tmp/old.log"
oldpid=$started
export RECOVERY_DIR="$tmp"
python3 - <<'PY'
import json, os, urllib.request
from pathlib import Path
def req(path, data=None, token=None):
    headers={"Content-Type":"application/json"}
    if token: headers["Authorization"]="Bearer "+token
    request=urllib.request.Request("http://127.0.0.1:18087/api"+path,
        data=None if data is None else json.dumps(data).encode(), headers=headers)
    with urllib.request.urlopen(request) as response: return json.loads(response.read() or b"null")
def login(name): return req("/login", {"username":name,"password":os.environ["SHUTTLE_DEMO_PASSWORD"]})["token"]
p, inspector=login("passenger"),login("inspector")
for seat in (1,2):
    b=req("/bookings",{"tripId":"trip-1","seat":seat,"requestKey":"recovery-"+str(seat)},p)
    if seat==1:
        ticket=req("/bookings/"+b["id"]+"/ticket",{},p)
        req("/board",{"tripId":"trip-1","code":ticket["code"]},inspector)
Path(os.environ["RECOVERY_DIR"],"token").write_text(p)
PY
kill "$oldpid"; wait "$oldpid" || true; oldpid=; started=
java -cp "$tmp/h2.jar" org.h2.tools.Script -url "$oldurl" -user sa -script "$tmp/backup.sql"
java -cp "$tmp/h2.jar" org.h2.tools.RunScript -url "$newurl" -user sa -script "$tmp/backup.sql"
# Revoke sessions in the restored database before reopening traffic.
java -cp "$tmp/h2.jar" org.h2.tools.Shell -url "$newurl" -user sa -sql 'DELETE FROM sessions' > "$tmp/revoke.log"
start=$(date +%s)
start_api "$candidate" "$newurl" 18088 "$tmp/new.log"
newpid=$started
python3 - <<'PY'
import json, os, urllib.request, urllib.error
from pathlib import Path
def req(path,data=None,token=None):
    headers={"Content-Type":"application/json"}
    if token: headers["Authorization"]="Bearer "+token
    r=urllib.request.Request("http://127.0.0.1:18088/api"+path,
        data=None if data is None else json.dumps(data).encode(),headers=headers)
    with urllib.request.urlopen(r) as response: return json.loads(response.read() or b"null")
def login(name): return req("/login",{"username":name,"password":os.environ["SHUTTLE_DEMO_PASSWORD"]})["token"]
old=Path(os.environ["RECOVERY_DIR"],"token").read_text()
try: req("/me",token=old)
except urllib.error.HTTPError as error: assert error.code==401
else: raise AssertionError("Restored session remained active")
bookings=req("/bookings",token=login("passenger"))
assert sorted(b["state"] for b in bookings)==["BOARDED","CONFIRMED"]
assert req("/observations",token=login("observer"))
dispatcher=login("dispatcher")
accounts=req("/accounts",token=dispatcher)
passenger=next(a for a in accounts if a["username"]=="passenger")
active=login("passenger")
req("/accounts/"+passenger["id"]+"/disable",{},dispatcher)
try: req("/me",token=active)
except urllib.error.HTTPError as error: assert error.code==401
else: raise AssertionError("Disabled account session remained active")
print("Restored candidate: sessions revoked, bookings, boarding, grants and account disable verified.")
PY
echo "Restore and migration readiness: $(($(date +%s)-start)) seconds"
kill "$newpid"; wait "$newpid" || true; started=
cat > "$tmp/CheckAudit.java" <<'JAVA'
import java.sql.*;
class CheckAudit {
    public static void main(String[] args) throws Exception {
        try (var connection = DriverManager.getConnection(args[0], "sa", "");
             var query = connection.prepareStatement("SELECT COUNT(*) FROM audit_events WHERE event_type=?")) {
            String[] events = {"BOOKED", "TICKET_ISSUED", "BOARDED", "ACCOUNT_DISABLED"};
            int[] minimum = {2, 1, 1, 1};
            for (int i = 0; i < events.length; i++) {
                query.setString(1, events[i]);
                try (var rows = query.executeQuery()) {
                    if (!rows.next() || rows.getInt(1) < minimum[i])
                        throw new AssertionError("Missing audit event: " + events[i]);
                }
            }
        }
    }
}
JAVA
java -cp "$tmp/h2.jar" "$tmp/CheckAudit.java" "$newurl"
# Roll back only after writers stop and restored sessions are revoked. This
# synthetic database has no cancelled trips requiring reconciliation.
java -cp "$tmp/h2.jar" org.h2.tools.Shell -url "$newurl" -user sa -sql 'DELETE FROM sessions' > "$tmp/revoke-rollback.log"
start_api "$tmp/old/server/target/campus-shuttle-api-0.3.0.jar" "$newurl" 18087 "$tmp/rollback.log"
python3 - <<'PY'
import json, os, urllib.request, urllib.error
def login(name):
    r=urllib.request.Request("http://127.0.0.1:18087/api/login",
        data=json.dumps({"username":name,"password":os.environ["SHUTTLE_DEMO_PASSWORD"]}).encode(),
        headers={"Content-Type":"application/json"})
    with urllib.request.urlopen(r) as response: return json.loads(response.read())
try: login("passenger")
except urllib.error.HTTPError as error: assert error.code==401
else: raise AssertionError("Disabled account authenticated after rollback")
assert login("inspector")["token"]
print("Rollback to v0.3.0: disabled account rejected and active inspector authenticated.")
PY
