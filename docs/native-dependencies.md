# Native mobile dependencies

The Android release runtime graph is recorded in [the inventory](inventories/android-release.json). It contains 87 resolved Maven modules, their dependency edges and license declarations found in cached module POMs. 81 modules have a direct declaration. The remaining six require further review, including four Flutter engine artifacts. POM metadata can omit inherited terms and does not by itself establish redistribution rights.

## Platform components

- The QR scanner uses mobile_scanner. Its Android implementation includes the bundled Google ML Kit barcode scanner. The resolved Google components in the inventory declare the [ML Kit terms](https://developers.google.com/ml-kit/terms). Review those terms and the [data disclosure guidance](https://developers.google.com/ml-kit/android-data-disclosure) before distribution.
- ML Kit may contact Google and send performance and utilization information. Google states that input data and the resulting output are processed on the device. Diagnostics may include device and app information, per-installation identifiers, performance metrics and API configuration. The app requests camera permission when scanning is used. Manual ticket entry is also available.
- On iOS, the scanner uses Apple Vision and AVFoundation. Review the applicable Apple SDK terms, Flutter engine notices and the resolved plugin dependencies for the intended distribution. The Flutter lockfile covers Dart packages, including plugin versions, and does not enumerate Apple system frameworks.

## Reproduce the Android snapshot

Use the Flutter and Android toolchain in [Development](development.md), then run from the repository root.

```sh
(cd mobile && flutter pub get --enforce-lockfile && flutter build apk --debug)
(cd mobile/android && ./gradlew -I ../../scripts/android-inventory.gradle :app:shuttleNativeInventory -PshuttleInventory=/tmp/shuttle-android-resolved.json)
python3 scripts/check-android-inventory.py /tmp/shuttle-android-resolved.json
```

After reviewing dependency changes, regenerate the license annotations using the same Gradle cache that resolved the graph.

```sh
python3 scripts/annotate-android-inventory.py /tmp/shuttle-android-resolved.json --output docs/inventories/android-release.json
```

The annotation script reads direct declarations from cached POMs. Investigate missing or inherited terms upstream and retain required notices. CI compares the resolved graph with the snapshot. The release includes this snapshot alongside the CycloneDX inventory. Signed packages and store submissions need a separate review of the actual build, notices, platform terms and privacy disclosures.
