#!/usr/bin/env bash
set -euo pipefail
platform=${1:?android or ios required}
device=${2:?device ID required}
root=$(cd "$(dirname "$0")/.." && pwd)
case "$platform" in
  android) base_url=http://10.0.2.2:8080/api ;;
  ios) base_url=http://127.0.0.1:8080/api ;;
  *) echo "Unsupported platform" >&2; exit 2 ;;
esac
# This password is used only by the disposable, in-memory demo database.
export SHUTTLE_DEMO_PASSWORD=simulator-test-only-2026
version=$(python3 - "$root/server/pom.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
print(ET.parse(sys.argv[1]).getroot().find("{http://maven.apache.org/POM/4.0.0}version").text)
PY
)
(cd "$root/server" && bash ../scripts/retry-maven.sh -B -ntp -DskipTests package)
# Fail before sending any test requests if another service owns the port.
python3 - <<'PYPORT'
import socket
with socket.socket() as sock:
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(("127.0.0.1", 8080))
PYPORT
log=$(mktemp)
java -jar "$root/server/target/campus-shuttle-api-$version.jar" --spring.profiles.active=demo \
  --server.address=127.0.0.1 --server.port=8080 \
  '--spring.datasource.url=jdbc:h2:mem:shuttle;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1' \
  --spring.datasource.username=sa --spring.datasource.password= > "$log" 2>&1 &
server_pid=$!
cleanup() {
  kill "$server_pid" 2>/dev/null || true
  rm -f "$log"
}
trap cleanup EXIT
ready=false
for _ in $(seq 1 90); do
  if curl --max-time 2 -fsS http://127.0.0.1:8080/api/health > /dev/null 2>&1; then
    if kill -0 "$server_pid" 2>/dev/null; then ready=true; fi
    break
  fi
  if ! kill -0 "$server_pid" 2>/dev/null; then break; fi
  sleep 1
done
if [[ "$ready" != true ]]; then echo "Demo API did not start" >&2; tail -30 "$log" >&2; exit 1; fi
cd "$root/mobile"
flutter pub get --enforce-lockfile
if [[ "$platform" == android ]]; then bash "$root/scripts/retry-mobile-build.sh"; fi
set -- --no-pub integration_test/booking_journey_test.dart -d "$device" \
  "--dart-define=API_BASE_URL=$base_url" "--dart-define=SHUTTLE_TEST_PASSWORD=$SHUTTLE_DEMO_PASSWORD"
if [[ "${SHUTTLE_FLUTTER_VERBOSE:-0}" == 1 ]]; then set -- --verbose "$@"; fi
flutter test "$@"
