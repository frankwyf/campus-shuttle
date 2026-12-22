#!/bin/bash
# Retry dependency transfer failures without masking build or test failures.
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
for attempt in 1 2 3; do
  extra=""
  if [ "$attempt" -gt 1 ]; then extra="-U"; fi
  if mvn ${extra:+$extra} "$@" > "$log" 2>&1; then
    cat "$log"
    exit 0
  fi
  cat "$log"
  if [ "$attempt" -eq 3 ] || ! grep -Eqi 'status code: (429|50[0-9])|Could not transfer artifact|Connection timed out|Read timed out|Connection reset' "$log"; then
    exit 1
  fi
  echo "Transient Maven dependency transfer failure. Retrying."
  sleep "$((attempt * 20))"
done
