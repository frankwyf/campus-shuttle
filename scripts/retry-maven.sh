#!/bin/bash
# Retry dependency transfer failures without masking build or test failures.
set -euo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT
script_dir=$(cd "$(dirname "$0")" && pwd)
use_alternate=false
for attempt in 1 2 3; do
  options=(-ntp)
  if [ "$attempt" -gt 1 ]; then options+=(-U); fi
  if [ "$use_alternate" = true ]; then
    if [ "$attempt" -eq 2 ]; then options+=(-s "$script_dir/maven-central-alt.xml"); fi
    if [ "$attempt" -eq 3 ]; then options+=(-s "$script_dir/maven-central-gcs.xml"); fi
  fi
  if mvn "${options[@]}" "$@" > "$log" 2>&1; then
    cat "$log"
    exit 0
  fi
  cat "$log"
  if [ "$attempt" -eq 3 ] || ! grep -Eqi 'status code: (429|50[0-9])|Could not transfer artifact|Connection timed out|Read timed out|Connection reset' "$log"; then
    exit 1
  fi
  if grep -q 'status code: 429' "$log"; then use_alternate=true; fi
  echo "Transient Maven dependency transfer failure. Retrying."
  sleep "$((attempt * 20))"
done
