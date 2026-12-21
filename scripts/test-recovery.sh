#!/bin/bash
set -euo pipefail
umask 077
repo=$(cd "$(dirname "$0")/.." && pwd)
jar=${1:?Pass the absolute path of the candidate server JAR}
tmp=$(mktemp -d /tmp/campus-recovery.XXXXXX)
name="campus-recovery-$$"
oldpid= newpid=
cleanup() {
  [ -z "$oldpid" ] || kill "$oldpid" 2>/dev/null || true
  [ -z "$newpid" ] || kill "$newpid" 2>/dev/null || true
  docker rm -f "$name" >/dev/null 2>&1 || true
  rm -rf "$tmp"
}
trap cleanup EXIT
export MYSQL_ROOT_PASSWORD=$(openssl rand -hex 24) MYSQL_PASSWORD=$(openssl rand -hex 24)
docker run --rm -d --name "$name" -e MYSQL_ROOT_PASSWORD -e MYSQL_PASSWORD -e MYSQL_USER=shuttle -e MYSQL_DATABASE=shuttle -p 127.0.0.1::3306 mysql@sha256:2eefa37102820b382a2655dd5f0d3c237dc9e7101881cf8606f0552b134676ac >/dev/null
for i in $(seq 1 90); do if docker exec "$name" sh -c 'mysqladmin ping -uroot -p"$MYSQL_ROOT_PASSWORD" --silent' >/dev/null 2>&1; then break; fi; sleep 1; done
port=$(docker port "$name" 3306/tcp | sed 's/.*://')
mkdir "$tmp/old"; git -C "$repo" archive v0.2.1 server | tar -x -C "$tmp/old"
(cd "$tmp/old/server" && mvn -o -B -ntp -DskipTests package > "$tmp/build.log" 2>&1)
export SHUTTLE_DB_USER=shuttle SHUTTLE_DB_PASSWORD="$MYSQL_PASSWORD" SHUTTLE_DEMO_PASSWORD=synthetic-recovery-password SPRING_PROFILES_ACTIVE=demo
export SHUTTLE_DB_URL="jdbc:mysql://127.0.0.1:$port/shuttle?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC"
PORT=18087 java -jar "$tmp/old/server/target/campus-shuttle-api-0.2.1.jar" > "$tmp/old.log" 2>&1 & oldpid=$!
for i in $(seq 1 90); do if curl -fsS http://127.0.0.1:18087/api/health >/dev/null 2>&1; then break; fi; kill -0 "$oldpid" || { tail -15 "$tmp/old.log"; exit 1; }; sleep 1; done
export TEST_DIR="$tmp"
python3 - <<'PY'
import json, os, urllib.request
from pathlib import Path
d=Path(os.environ['TEST_DIR'])
def req(path, data=None, token=None, port=18087):
    h={'Content-Type':'application/json'}
    if token: h['Authorization']='Bearer '+token
    r=urllib.request.Request(f'http://127.0.0.1:{port}/api'+path, data=None if data is None else json.dumps(data).encode(), headers=h)
    with urllib.request.urlopen(r) as resp: return json.loads(resp.read() or b'null')
def login(u): return req('/login',{'username':u,'password':'synthetic-recovery-password'})['token']
p=login('passenger'); ins=login('inspector')
b=req('/bookings',{'tripId':'trip-1','seat':1,'requestKey':'recovery-test'},p)
t=req('/bookings/'+b['id']+'/ticket',{},p)
req('/board',{'tripId':'trip-1','code':t['code']},ins)
(d/'token').write_text(p)
print('v0.2.1: synthetic booking and boarding completed')
PY
kill "$oldpid"; wait "$oldpid" || true; oldpid=
docker exec "$name" sh -c 'mysqldump --single-transaction --no-tablespaces -uroot -p"$MYSQL_ROOT_PASSWORD" shuttle' > "$tmp/backup.sql" 2>/dev/null
docker exec "$name" sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE recovered; GRANT ALL ON recovered.* TO '\''shuttle'\''@'\''%'\'';"' 2>/dev/null
start=$(date +%s)
docker exec -i "$name" sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" recovered' < "$tmp/backup.sql" 2>/dev/null
export SHUTTLE_DB_URL="jdbc:mysql://127.0.0.1:$port/recovered?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=UTC"
PORT=18088 java -jar "$jar" > "$tmp/new.log" 2>&1 & newpid=$!
for i in $(seq 1 90); do if curl -fsS http://127.0.0.1:18088/api/ready >/dev/null 2>&1; then break; fi; kill -0 "$newpid" || { tail -20 "$tmp/new.log"; exit 1; }; sleep 1; done
end=$(date +%s)
python3 - <<'PY'
import json, os, urllib.request, urllib.error
from pathlib import Path
def req(path,data=None,token=None):
    h={'Content-Type':'application/json'}
    if token: h['Authorization']='Bearer '+token
    r=urllib.request.Request('http://127.0.0.1:18088/api'+path,data=None if data is None else json.dumps(data).encode(),headers=h)
    with urllib.request.urlopen(r) as resp: return json.loads(resp.read() or b'null')
def login(u): return req('/login',{'username':u,'password':'synthetic-recovery-password'})['token']
old=(Path(os.environ['TEST_DIR'])/'token').read_text()
assert req('/me',token=old)['username']=='passenger'
d=login('dispatcher')
accounts=req('/accounts',token=d)
assert all(a['enabled'] for a in accounts)
assert req('/bookings',token=old)[0]['state']=='BOARDED'
req('/accounts/passenger/disable',{},d)
try: req('/me',token=old)
except urllib.error.HTTPError as e: assert e.code==401
else: raise AssertionError('restored token remained active')
assert req('/observations',token=login('observer')) is not None
print('restored: legacy session, boarded booking, grant and account state verified; disabled session rejected')
PY
echo "Restore + migration readiness elapsed: $((end-start)) seconds"
