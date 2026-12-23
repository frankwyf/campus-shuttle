# Replacement and recovery

Passengers select a replacement, confirm each segment and return to My bookings
to resume after signing in again. A full or cancelled segment cannot be
confirmed. Use Replan remaining to select a new route while keeping confirmed
segments. Closing preserves confirmed bookings. Cancel unwanted bookings separately.

## Pilot recovery

Stop writes and take a protected MySQL backup before V12. Restore into an
isolated database, run migrations using the migration identity, and start the
API with the restricted runtime identity. Revoke restored sessions before
allowing traffic. Verify bookings, cancellations, boarding, audit events and
draft progress. Record the backup cutoff, elapsed recovery time and any lost
writes. The disposable drill is `bash scripts/test-mysql-recovery.sh` with a
candidate JAR argument as described in the script. Keep backups protected and
apply the pilot owner's retention policy.

For LAN devices configure an HTTPS endpoint with a certificate trusted by each
device and a matching hostname. Test sign-in, QR scanning and sign-out on each
platform. Simulator results cover app flows. Physical devices and signed
distribution require separate evidence.
