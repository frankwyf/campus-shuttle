# Testing

## Local checks

Run `make check` with the prerequisites in [Development](development.md). Run the Python experiments and the static showcase tests separately.

CI includes a disposable MySQL integration job. Set the documented test environment variables in the CI workflow to run that test locally against an isolated database.

The API tests cover role checks, booking ownership, concurrent seat claims, cancellation, ticket reuse, grants, calendar exceptions, rerouting, incident acknowledgement and planner agreement with an independent enumeration over synthetic networks.

The web checks run TypeScript compilation, unit tests, a production build and npm audit. Flutter checks run analysis and API and widget tests. CI also builds Android and the iOS simulator. The mobile journey workflow runs a shared passenger-to-inspector test on both platforms against a disposable API. It exercises manual ticket entry and QR display. Camera scanning and signed device distribution require separate device testing. The iOS CI job bounds simulator boot and journey execution. It restarts the simulator and retries once with verbose logs after a journey timeout.

## HTTP smoke test

With a fresh local demo running, run `python3 scripts/smoke.py` from the project root. The test creates and boards a demo booking. Use only a disposable demo database.

## Security checks

The security workflow generates a package inventory and queries OSV. Public repositories can also run dependency review and CodeQL. Review findings and deployment-specific risks before release. Mobile device interaction and signed distribution require separate verification.

## Planner benchmark

Set `SHUTTLE_PLANNER_BENCHMARK=true` and run `mvn -Dtest=PlannerBenchmarkTest test` from `server/` to measure a seeded synthetic network. Results depend on the machine and JVM.

## Mobile journey

With the Android emulator or iOS simulator already running, use one of the following commands from the root. Port 8080 must be free. The script starts a disposable demo API and stops it on exit.

```sh
bash scripts/ci-mobile-journey.sh android emulator-5554
bash scripts/ci-mobile-journey.sh ios SIMULATOR_UDID
```
