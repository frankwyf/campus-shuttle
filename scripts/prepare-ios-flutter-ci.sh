#!/usr/bin/env bash
# Work around Flutter's iOS simulator log-stream race on ephemeral CI runners.
# The patch is from Flutter commit c3ed85ef987759ee54a6bce275490cde2a238dc1
# (BSD-3-Clause). https://github.com/flutter/flutter/pull/193142
# License text is in licenses/Flutter-BSD-3-Clause.txt.
set -euo pipefail
[ "${GITHUB_ACTIONS:-}" = true ] || { echo 'Run only on a disposable GitHub Actions runner' >&2; exit 1; }
root=$(cd "$(dirname "$0")/.." && pwd)
sdk=$(python3 - "$(command -v flutter)" <<'PY'
from pathlib import Path
import sys
print(Path(sys.argv[1]).resolve().parent.parent)
PY
)
source_file=packages/flutter_tools/lib/src/ios/simulators.dart
before=1971dda0d9ac300d57be248e4ec3bae7ab3f327a
after=243d67e7c48153bfac4976dab855ac0e92761cbc
[ "$(git -C "$sdk" hash-object "$source_file")" = "$before" ] || {
  echo 'Unexpected Flutter source revision, review the simulator workaround' >&2; exit 1;
}
git -C "$sdk" apply --check "$root/scripts/flutter-ios-log-stream.patch"
git -C "$sdk" apply "$root/scripts/flutter-ios-log-stream.patch"
[ "$(git -C "$sdk" hash-object "$source_file")" = "$after" ] || exit 1
# Rebuild the tool snapshot from the patched source on this runner only.
rm -f "$sdk/bin/cache/flutter_tools.snapshot" "$sdk/bin/cache/flutter_tools.stamp"
flutter --version
