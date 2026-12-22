#!/bin/bash
# Use disposable simulators to avoid migration state from hosted image devices.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"
tmp=$(mktemp -d)
device=
cleanup_device() {
  if [ -n "$device" ]; then
    python3 scripts/run-with-timeout.py 60 xcrun simctl shutdown "$device" >/dev/null 2>&1 || true
    python3 scripts/run-with-timeout.py 60 xcrun simctl delete "$device" >/dev/null 2>&1 || true
    device=
  fi
}
cleanup() { cleanup_device; rm -rf "$tmp"; }
trap cleanup EXIT
python3 scripts/run-with-timeout.py 120 xcrun simctl list devices available --json > "$tmp/devices.json"
python3 scripts/run-with-timeout.py 120 xcrun simctl list devicetypes --json > "$tmp/types.json"
read -r runtime device_type < <(python3 - "$tmp/devices.json" "$tmp/types.json" <<'PYSELECT'
import json, re, sys
devices = json.load(open(sys.argv[1]))["devices"]
types = {d["name"]: d["identifier"] for d in json.load(open(sys.argv[2]))["devicetypes"]}
candidates = [(tuple(map(int, re.findall(r"\d+", runtime))), name == "iPhone 16 Pro",
               runtime, types[name])
              for runtime, group in devices.items() if "iOS" in runtime
              for d in group if d.get("isAvailable") and (name := d["name"]).startswith("iPhone")
              and name in types]
if not candidates:
    raise SystemExit("No available iPhone simulator type")
_, _, runtime, device_type = max(candidates)
print(runtime, device_type)
PYSELECT
)
for attempt in 1 2; do
  device=$(python3 scripts/run-with-timeout.py 120 xcrun simctl create "shuttle-ci-${GITHUB_RUN_ID:-local}-$attempt" "$device_type" "$runtime")
  result=124
  if python3 scripts/run-with-timeout.py 180 xcrun simctl boot "$device" &&
     python3 scripts/run-with-timeout.py 600 xcrun simctl bootstatus "$device" -b; then
    if SHUTTLE_FLUTTER_VERBOSE=$((attempt - 1)) python3 scripts/run-with-timeout.py 900 bash scripts/ci-mobile-journey.sh ios "$device"; then
      exit 0
    else
      result=$?
    fi
  fi
  cleanup_device
  if [ "$result" -ne 124 ]; then exit "$result"; fi
  echo "Simulator or journey timed out. Retrying with a fresh device."
done
exit 124
