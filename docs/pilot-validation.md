# Pilot candidate validation

## Scope

Use synthetic data and an isolated environment. The candidate covers a
single-instance self-hosted API, the web workspace and Android/iOS clients.
Real-device signing, live vehicle feeds, identity federation and deployment
with real users remain separate decisions.

## Reproduce

1. Run the three language Quick Starts from a clean checkout. Check local
   documentation with `python3 scripts/check-docs.py` and versions with
   `python3 scripts/check-version.py --tag v0.5.0`.
2. Build the API with `mvn -B -ntp verify` in `server/`. Run the web and
   Flutter checks in [contributor guidance](../AGENTS.md).
3. Run `scripts/test-pilot-recovery.sh` with the absolute candidate JAR path.
   The drill builds v0.3.0 from the tag, backs up an isolated H2 database,
   restores it, revokes sessions and checks bookings, boarding, grants and audit
   events after migration. It disables a passenger, revokes sessions again and
   verifies the account remains disabled after rolling back to v0.3.0. The CI
   server job runs this drill on the candidate. Rollback is tested without
   cancelled trips, which require separate reconciliation.
   Use [the MySQL recovery drill](../scripts/test-mysql-recovery.sh) on a disposable
   Docker host for database-specific verification.
4. Review [capacity measurements](operations-metrics.md), CI, security and
   mobile journey checks for the exact candidate commit. Record any skipped
   checks and device limitations.
5. Follow the [release process](release.md). The maintainer approves the exact
   commit, three release notes and publication scope before a tag or manual
   Release/Pages workflow is started. Verify checksums and attestations after
   publication.

## Rollback

Stop writers, retain the backup and cancellation records, and review all
confirmed and boarded bookings. Revoke restored sessions before reopening
traffic. Older APIs do not filter the new cancellation table. Keep them offline
until cancelled trips have been handled explicitly. Rehearse rollback on a
copy of the database.
