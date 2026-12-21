# Developer guide

## Local toolchain

Use Java 21, Maven 3.9, Node.js 22, Python 3 and Flutter 3.50.3. Android builds need the Android SDK. iOS simulator builds need macOS and Xcode. Docker Compose provides the MySQL demo.

```sh
cd server && mvn -B -ntp verify
```

In a separate shell from the repository root

```sh
cd web && npm ci && npm test && npm run build && npm audit --audit-level=high
```

```sh
cd mobile && flutter pub get --enforce-lockfile && flutter analyze && flutter test
```

Run `make check` from the root for the combined checks. Android uses `10.0.2.2` to reach the host API and the iOS simulator uses `127.0.0.1`. Override with `--dart-define=API_BASE_URL=https://your-api.example/api` when needed. Release builds require HTTPS.

## Change workflow

1. Create a focused branch and add tests for behavior and authorization boundaries.
2. Keep schema migrations immutable after release. Add a migration for schema changes.
3. Update `scripts/generate-openapi.py` and run `make openapi` when the API changes.
4. Run the checks, update relevant guides and open a pull request. CI includes disposable MySQL, Android, iOS simulator and offline experiment checks.

## Documentation and releases

Regenerate diagrams with `python3 scripts/generate-diagrams.py`. Capture screenshots only from a fresh synthetic demo with `node scripts/capture-workspace.mjs`. Review images and artifacts for sensitive paths and data.

The [release process](../../release.md) covers tags, checksums, SBOM and manual publication. Release and Pages workflows require maintainer action. See [Contributing](../../../CONTRIBUTING.md) and [AGENTS.md](../../../AGENTS.md) for project conventions.

---

[English](../en/contributing.md) · [简体中文](../zh-CN/contributing.md) · [日本語](../ja/contributing.md)
