# Release process

## Candidate checks

1. Run the CI checks on the candidate commit and review security findings.
2. Review the complete Git history, tracked files, generated artifacts, dependency licenses and synthetic data.
3. Rebuild from a clean checkout and verify the API, web, Android and iOS simulator paths.
4. Confirm the repository name, visibility, license, commit and release notes with the owner before publication.

## GitHub settings

Enable pull requests and required CI checks on the default branch. Enable Dependabot alerts and updates, private vulnerability reporting and code scanning where available. The security workflow runs CodeQL and dependency review on public repositories. Availability and limits depend on GitHub settings and plan.

## Release

Create a version tag on a reviewed commit from `main`. Run the manual release workflow with that existing tag. It verifies the tag is reachable from `main`, rebuilds the API and web, creates a source archive and a CycloneDX inventory of packaged API libraries and locked client packages, then publishes checksums with the release. It also builds a debug-signed demonstration APK. The workflow requires explicit invocation and repository write permission.

The demo APK is intended for emulators and local testing. Android and iOS distribution signing and app store submission are separate processes. Never commit signing keys or provisioning profiles. After publication, verify anonymous clone, Quick Start, required checks, tag, release assets and checksums.

The inventory covers packaged Java libraries, npm packages and hosted Dart packages. Native Android and iOS transitive dependencies require separate platform inventories before distributing signed applications.

## Showcase

Configure GitHub Pages to use Actions and manually run the Publish showcase workflow on `main` after approving the public content. It deploys a static, synthetic planner and a product screenshot. Preview locally with `python3 scripts/build-site.py --output /tmp/campus-showcase` and serve that directory with a local HTTP server.
