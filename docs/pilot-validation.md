# Pilot candidate validation

## Scope

Use synthetic data and an isolated environment. The candidate covers a
single-instance self-hosted API, the web workspace and Android/iOS clients.
Real-device signing, live vehicle feeds, identity federation and deployment
with real users require separate decisions.

## Reproduce

1. Run the three language Quick Starts from a clean checkout. Check
   `python3 scripts/check-docs.py` and `python3 scripts/check-version.py --tag v0.7.0`
   for the v0.7.0 candidate.
2. Run the API, Web and Flutter checks in [contributor guidance](../AGENTS.md).
3. Run `bash scripts/test-pilot-deployment.sh` on a disposable Docker host.
   The drill uses a temporary trusted certificate and checks independent
   client limits, proxy forwarding and network boundaries.
4. Build the candidate JAR and run
   `bash scripts/test-mysql-recovery.sh /absolute/path/to/candidate.jar`.
   The drill upgrades a v0.6.0 synthetic database, restores an isolated copy,
   checks restricted runtime access and session revocation, then restores
   V12 draft progress into a second database. Record the reported readiness
   duration and the backup cutoff. A separate rollback runs against the
   first recovered copy with the v0.6.0 API.
5. Run `bash scripts/test-mysql-benchmark.sh /absolute/path/to/candidate.jar /private/output`.
   Compare query plans, response size, success latency, rejection rate and
   memory on equivalent machines. See [measurements](planner-measurements.md).
6. Review CI, security and mobile journey checks for the exact candidate commit.
   Record physical-device TLS and scanning results separately from simulators.
7. Follow the [release process](release.md). The owner approves the exact commit,
   three release notes and publication scope before a tag or manual Release or
   Pages workflow is started.

## Rollback

Stop writers, protect the backup and restore into an isolated database.
Revoke restored sessions and verify bookings, boarding, grants, cancellations,
audit events and replacement drafts before reopening. Reconcile writes after
the backup cutoff. Preserve confirmed bookings when closing drafts. Use the
v0.6.0 API only with its compatible data and runtime configuration.

The v0.7.0 candidate introduces no database migration. After a restart, sign
in as the same passenger to resume a saved replacement. Recheck the remaining
seat and trip before confirming each segment. If a segment has filled, replan
the remaining legs and retain already confirmed bookings. Temporary assistant
goal context is cleared on sign-out or API change and needs to be entered again.
The [goal and dispatcher flows](flows.md) show the authorization boundaries.
