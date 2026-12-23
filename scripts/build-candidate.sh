#!/bin/bash
# Build a private candidate from the exact main commit. This script never publishes.
set -euo pipefail
umask 077
repo=$(cd "$(dirname "$0")/.." && pwd)
sha=${1:?Pass the full main commit SHA}
output=${2:?Pass a new private output directory}
# Resolve the caller's path before changing into the temporary source tree.
case "$output" in /*) ;; *) output="$PWD/$output" ;; esac
[[ "$sha" =~ ^[0-9a-f]{40}$ ]] || { echo "Expected full SHA" >&2; exit 1; }
[ "$(git -C "$repo" rev-parse refs/remotes/origin/main)" = "$sha" ] || {
  echo "Candidate must match the fetched origin/main commit" >&2; exit 1;
}
[ ! -e "$output" ] || { echo "Output already exists" >&2; exit 1; }
tmp=$(mktemp -d "${TMPDIR:-/tmp}/campus-candidate.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/source" "$tmp/artifacts"
git -C "$repo" archive "$sha" | tar -x -C "$tmp/source"
cd "$tmp/source"
python3 scripts/check-version.py
(cd server && bash ../scripts/retry-maven.sh -B -ntp verify)
(cd web && npm ci && npm test && npm run build && npm audit --audit-level=high)
(cd mobile && flutter pub get --enforce-lockfile && flutter analyze && flutter test && bash ../scripts/retry-mobile-build.sh)
(cd mobile/android && ./gradlew -I ../../scripts/android-inventory.gradle :app:shuttleNativeInventory "-PshuttleInventory=$tmp/android-resolved.json")
python3 scripts/check-android-inventory.py "$tmp/android-resolved.json"
set -- server/target/campus-shuttle-api-*.jar
[ "$#" -eq 1 ] && [ -f "$1" ] || { echo "Expected one API JAR" >&2; exit 1; }
cp "$1" "$tmp/artifacts/api.jar"
tar -czf "$tmp/artifacts/web.tar.gz" -C web/dist .
git -C "$repo" archive --format=tar.gz -o "$tmp/artifacts/source.tar.gz" "$sha"
python3 scripts/generate-sbom.py --jar "$tmp/artifacts/api.jar" --coordinates server/target/dependency-coordinates.txt --output "$tmp/artifacts/sbom.cdx.json"
cp docs/inventories/android-release.json "$tmp/artifacts/android-native-inventory.json"
python3 scripts/audit-osv.py "$tmp/artifacts/sbom.cdx.json" --output "$tmp/artifacts/osv.json" --fail-on-findings
python3 scripts/check-artifacts.py "$tmp/artifacts"
(cd "$tmp/artifacts" && shasum -a 256 api.jar web.tar.gz source.tar.gz sbom.cdx.json android-native-inventory.json osv.json > SHA256SUMS && shasum -a 256 -c SHA256SUMS)
mkdir -p "$(dirname "$output")"
mv "$tmp/artifacts" "$output"
printf '%s\n' "$sha" > "$output/SOURCE_SHA"
echo "Private candidate built. No tag, release or Pages deployment was created."
