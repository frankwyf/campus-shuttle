# Development

## Prerequisites

Use Java 21 and Maven 3.9, Node.js 22 and npm, Flutter 3.50.3 with the Android SDK, and macOS with Xcode for iOS builds. Python 3 runs the offline experiments and contract generator.

## API

```sh
cd server
SHUTTLE_DEMO_PASSWORD='choose-a-local-password' SPRING_PROFILES_ACTIVE=demo mvn spring-boot:run
```

Use a local password of 12–72 UTF-8 bytes. The demo profile defaults to an in-memory database. For MySQL, set `SHUTTLE_DB_URL`, `SHUTTLE_DB_USER` and `SHUTTLE_DB_PASSWORD`. The normal profile requires these settings and does not seed demo accounts.

For a fresh non-demo database, explicitly set `SHUTTLE_BOOTSTRAP_USERNAME` and `SHUTTLE_BOOTSTRAP_PASSWORD` to create the first dispatcher. Remove both settings after the first start. Bootstrap refuses to change an existing accounts table. Use the dispatcher workspace to provision other roles. Protect all credentials in a secret manager.

## Web

```sh
cd web
npm ci
npm run dev
```

The Vite development server proxies API requests to port 8080. Run `npm test`, `npm run build` and `npm audit --audit-level=high` for checks.

## Mobile

```sh
cd mobile
flutter pub get --enforce-lockfile
flutter analyze
flutter test
flutter run
```

Android emulators use `10.0.2.2` for the host API. iOS simulators use `127.0.0.1`. For another address, pass `--dart-define=API_BASE_URL=https://your-api.example/api`. Release builds require HTTPS. A physical device needs a reachable, appropriately secured API. Camera permission is required for QR scanning.

Build Android with `flutter build apk --debug`. On macOS, validate iOS with `flutter build ios --simulator --no-codesign`. Distribution signing and store accounts are outside the demo setup.

## Checks

```sh
make check
python3 -m unittest discover -s evals -p 'test_*.py'
python3 evals/experiments.py
make openapi
```

The OpenAPI contract is generated from `scripts/generate-openapi.py` and served as a static JSON file. Update it when changing endpoints. CI builds the API, web, Android and iOS clients and runs the synthetic experiments.

## Documentation visuals

Regenerate the original SVG diagrams with `python3 scripts/generate-diagrams.py`. The diagrams use synthetic examples and are committed alongside their generator.

To recapture the product screenshots, start a fresh local demo with `make demo`, then run `node scripts/capture-workspace.mjs` using Node.js 22 or newer and Chrome. Set `CHROME_BIN` to the Chrome executable if it is in a different location. The script reads the local demo password from `.env`, opens an isolated browser profile and writes only screenshots to `docs/images/`. Review the images before committing them.
