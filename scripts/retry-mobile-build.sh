#!/bin/bash
# Retry transient Android dependency downloads at most twice.
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
for attempt in 1 2 3; do
  if flutter build apk --debug > "$log" 2>&1; then
    cat "$log"
    exit 0
  fi
  cat "$log"
  if [ "$attempt" -eq 3 ] || ! grep -Eqi 'Premature EOF|Could not get resource|Could not download|error while downloading artifacts|HTTP (429|50[0-9])' "$log"; then
    exit 1
  fi
  echo "Transient Android dependency download failure. Retrying."
  sleep "$((attempt * 10))"
done
