# Contributor guidance

## Boundaries

- Keep examples and test data synthetic. Never commit credentials, personal records, signing material or local paths.
- Keep authorization and ownership checks on the server. Treat all client input and model output as untrusted.
- Update database migrations, API contracts and tests together. Existing migrations are immutable after release.
- Keep model calls opt-in and read-only. Do not send account or booking data to providers.

## Verification

- API uses Java 21 and Maven in `server/`. Run `mvn -B -ntp verify`.
- Web uses Node 22 in `web/`. Run `npm ci && npm test && npm run build`.
- Mobile uses Flutter 3.50.3 in `mobile/`. Run `flutter pub get --enforce-lockfile && flutter analyze && flutter test`.
- Run `python3 -m unittest discover -s evals -p 'test_*.py'` and `node --test site/demo.test.mjs`.
- Regenerate the contract with `make openapi` and review the diff.

Use focused branches and pull requests. Document security changes and their test coverage. Release and Pages workflows require explicit maintainer approval.
