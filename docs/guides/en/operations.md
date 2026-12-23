# Operations and security

## Local demo

The Compose configuration binds the API and web ports to loopback and seeds fictional data. The generated `.env` is excluded from Git. Keep it private and do not reuse its credentials elsewhere. The demo profile is intended for evaluation.

## Self-hosting checklist

1. Provision a restricted MySQL database and encrypted backups. Apply Flyway migrations through the API startup process.
2. Run the normal API profile with `SHUTTLE_DB_URL`, `SHUTTLE_DB_USER` and `SHUTTLE_DB_PASSWORD` from a secret manager. Keep the demo profile disabled.
3. On an empty database, set `SHUTTLE_BOOTSTRAP_USERNAME` and `SHUTTLE_BOOTSTRAP_PASSWORD` to create the first dispatcher. Remove the bootstrap settings after startup.
4. Terminate TLS at a trusted edge and set `SHUTTLE_WEB_ORIGIN` to the intended web origin. Restrict database access and configure shared rate limits for multiple API instances.
5. Define monitoring, log access, retention, deletion and incident response before onboarding real users. Test backup restoration in an isolated environment and revoke restored sessions.

## Security model

The API validates bearer sessions, roles, booking ownership, inspector assignments and observer grants. Sessions expire after one hour. Tickets are short-lived and single-use. The audit table records actor and resource identifiers and is not tamper-evident.

Vehicle positions are simulated from stop coordinates. The clients do not collect device GPS. Optional model calls require opt-in and server configuration. Review [data handling](../../privacy.md) and [security controls](../../security.md) for limits.

## Troubleshooting and reporting

Inspect `docker compose logs server` for local startup problems and review logs before sharing. A changed `.env` does not rotate an already initialized database account. Coordinate rotation with the database owner.

Report vulnerabilities through the private channel described in [SECURITY.md](../../../SECURITY.md). Avoid posting personal data or credentials in public issues.

Further guidance is in [Operations](../../operations.md).

## Pilot upgrade and recovery

Back up the database before V8 and V9. V8 adds cancellation records while retaining trip and booking IDs. V9 adds
an index for bounded session cleanup. Stop writers before restoring a backup or
rolling back to an older API. Revoke restored sessions, verify bookings,
boarding and observer grants, and review cancellations before reopening
traffic. Use a disposable environment for the recovery drill.

The dispatcher metrics endpoint reports bounded operation distributions.
See [measurement and capacity guidance](../../operations-metrics.md) for
units, admission limits and reproduction. Restrict the endpoint to the
administrative network.

Successful logins remove up to 100 expired session rows using an expiry index.
Expired tokens are rejected immediately, even before cleanup. Session records
are retained only until a later successful login removes them.

---

[English](../en/operations.md) · [简体中文](../zh-CN/operations.md) · [日本語](../ja/operations.md)

## Account and cancellation lifecycle

Disabling an account revokes its sessions, sharing grants and inspector assignments. Future confirmed bookings are cancelled and seats released. Unused tickets are invalidated. Boarded records and audit history remain. Password reset revokes sessions and preserves bookings and grants. A disabled account cannot be restored through the API.

Dispatchers select a public cancellation category and may enter an internal note. The public endpoint returns a fixed description. Legacy free-text reasons are mapped to a general service disruption. Dispatchers can review internal notes through the restricted cancellation endpoint.

## Single-instance TLS pilot

Use Docker Compose v2 and a trusted TLS certificate. Prepare a private directory with `tls.crt` and `tls.key`. Supply the following variables through a protected shell or secret manager. Generate separate random hexadecimal database passwords with `openssl rand -hex 24`. The dispatcher password must contain 12–72 UTF-8 bytes.

| Variable | Purpose |
| --- | --- |
| `SHUTTLE_DB_ROOT_PASSWORD` | MySQL initialization and backup administrator |
| `SHUTTLE_MIGRATION_PASSWORD` | Schema migration user |
| `SHUTTLE_DB_PASSWORD` | Runtime user, hexadecimal, at least 32 characters |
| `SHUTTLE_TLS_DIR` | Absolute certificate directory |
| `SHUTTLE_WEB_ORIGIN` | HTTPS origin, for example `https://localhost:8443` |
| `SHUTTLE_BOOTSTRAP_USERNAME`, `SHUTTLE_BOOTSTRAP_PASSWORD` | First dispatcher, used once |

From the repository root, initialize the empty database, then switch to the runtime account.

```sh
docker compose -f ops/pilot/compose.yaml -f ops/pilot/migrate.yaml -f ops/pilot/bootstrap.yaml up -d --build --wait web
docker compose -f ops/pilot/compose.yaml up -d --wait web edge
unset SHUTTLE_BOOTSTRAP_USERNAME SHUTTLE_BOOTSTRAP_PASSWORD
```

The edge binds to loopback port 8443. Configure a reviewed ingress for remote access. MySQL and the API have no host ports. The edge blocks metrics. Inspect metrics through the private service network with an authorized dispatcher. Keep migration credentials out of the steady-state API container. The sample passes secrets through container environments, which Docker administrators can inspect. Use your platform's secret management and encrypted backups for a real installation.

For an upgrade, stop incoming writes, take and verify a consistent backup, and run the migration overlay without the bootstrap overlay. Replace the API with the base configuration after migration. For rollback, stop writes and restore to an isolated database. Revoke restored sessions. Before starting v0.4, replace internal cancellation notes in the live copy with public descriptions and retain the original only in protected backups. Verify bookings, boarding, grants and audit events before reopening. Changes after the backup need reconciliation and may be lost.

Run the disposable drills with `bash scripts/test-pilot-deployment.sh` and `bash scripts/test-mysql-recovery.sh /absolute/path/to/candidate.jar`. They require a working Docker daemon, Java 21 and Maven. The deployment drill uses a temporary self-signed certificate. The MySQL drill records readiness time and uses synthetic records.

## Disruption capacity preview

In Operations, enter the cancelled trip ID, its local service date, up to 16 candidate trip IDs and an optional extra trip ID. Candidates must share the original origin and destination, depart no earlier than the cancelled trip and fall within the selected day. The date uses the browser's local time zone. The preview shows affected cancelled bookings and compares free-seat allocation with and without the extra trip. Each candidate seat pool is counted once. The result is a snapshot and can change as bookings change.

Only dispatchers can access the preview. It makes no bookings or schedule changes. Review actual vehicle and driver availability separately, then use the existing publication and cancellation workflows for any approved change.
