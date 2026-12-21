# Release and contribution workflow

Changes move through a focused branch and pull request. The default branch requires successful checks and a PR. Independent approval is currently optional for the single-maintainer project.

1. Run the checks in the [developer guide](contributing.md) and open a pull request.
2. CI checks the API, MySQL integration, web, Android, iOS simulator and experiments. Security checks include dependency review, OSV and CodeQL where available.
3. Merge after checks pass. Create an annotated version tag on the reviewed main commit.
4. Run **Prepare and publish release** manually with the existing tag. The workflow verifies ancestry and versions, rebuilds artifacts and scans them before publishing.
5. Verify the release assets and SHA256SUMS. The release includes the API JAR, web archive, source archive and CycloneDX inventory. Signed mobile packages require separate distribution credentials.

The **Publish showcase** workflow deploys the synthetic static demo from main to GitHub Pages. See [operations](operations.md) for deployment responsibilities. The inventory covers packaged Java and locked web and Dart dependencies. Native mobile dependencies need separate inventories before signed distribution.

The release includes the [Android native inventory](../../native-dependencies.md). CI runs a shared booking and manual check-in journey on Android and iOS simulators. Signed distribution and camera scanning need separate verification.

---

[English](../en/releases.md) · [简体中文](../zh-CN/releases.md) · [日本語](../ja/releases.md)
