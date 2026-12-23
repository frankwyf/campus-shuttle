# Operations

## Local demo

Run `make demo` to create local credentials and start Compose. The database volume persists across `make stop`. Inspect service health with `docker compose ps`. Use `docker compose logs server` for application startup diagnostics and review logs before sharing them.

The generated `.env` is local and excluded from Git. Changing its database credentials after volume initialization does not rotate the database account. Coordinate database and application credential changes with the database owner.

## Self-hosting

Use the normal API profile with a managed MySQL database, TLS and a secret manager. Bootstrap the first dispatcher only on an empty database, then remove bootstrap settings. Restrict database network access and disable the demo profile. Configure `SHUTTLE_WEB_ORIGIN` for the intended web origin.

The Compose file is a loopback development setup. A public deployment needs an HTTPS reverse proxy, operational monitoring, shared rate limits and an independent review of retention, access and incident response.

## Backup and recovery

Back up the database with the deployment's encrypted backup service. Include schema history and verify restoration into an isolated database. Restrict access to backups, apply retention limits and test recovery before relying on them. Restoring a backup can restore active sessions, so revoke sessions after recovery.

## Incident response

Review the dispatcher queue and acknowledge reports after human review. The application does not contact emergency services. For a security incident, restrict access, rotate affected credentials and preserve only the evidence needed under the applicable retention policy.

## Account lifecycle and recovery

Dispatchers can list accounts with `GET /api/accounts`, disable non-dispatcher
accounts with `POST /api/accounts/{id}/disable`, and reset passwords with
`POST /api/accounts/{id}/reset-password` and a JSON `password` field. Passwords
must be 12–72 UTF-8 bytes. Use TLS and never log request bodies. A reset revokes
all sessions, including the operator's own sessions if resetting their account.
Disabling is permanent through the API. The password hash is invalidated for
compatibility with older servers that do not check account state. Resetting a
disabled account is rejected. It preserves historical bookings,
inspections and audit records. Dispatcher accounts cannot be disabled through
the API, so the recovery operator cannot accidentally be locked out. Restore
access to a disabled account through a separately reviewed database recovery
procedure. Existing clients retain the login and account response formats.
Requests already authorized when a change occurs may finish. New requests
check the account state and session on every call.

## Runtime limits

The single-instance API admits at most four simultaneous password checks,
eight planning requests and two external explanations. Login allows 30 attempts
per remote address per minute and tracks at most 10,000 addresses. Busy
requests return HTTP 429. External responses are limited to 32 KiB and 15
seconds, with a timetable fallback. Database connections and queries have
bounded waits. `GET /api/ready` checks the database and returns 503 when
unavailable. Dispatcher-only `GET /api/metrics` exposes aggregate request
counts, elapsed nanoseconds and 429 counts. Restrict this endpoint at the
reverse proxy. Configure the proxy to overwrite client address headers and
configure trusted proxies explicitly before enabling forwarded address
handling. The default uses the socket peer address. Multiple replicas need
a shared limiter and separate load testing.

## Synthetic recovery drill

Build the candidate JAR and run `bash scripts/test-recovery.sh /absolute/path/to/candidate.jar`
with Docker, Java 21 and Maven available. The drill starts an isolated MySQL
container, builds the v0.2.1 server from its tag, creates a synthetic boarded
booking, restores a transaction-consistent dump into an empty database, and
starts the candidate against the restored database. It checks legacy session
compatibility, booking state, grants and revocation. It deletes only its own
temporary container and temporary files on exit. Ports 18087 and 18088 must
be free. The local rehearsal completed restore and migration readiness in
2 seconds on an Apple Silicon development machine. This is a small synthetic
dataset and does not establish a production recovery objective.

## Release verification

Dispatch the release workflow at the commit identified by the version tag.
The tag must resolve to the workflow commit on main. The latest main push
runs for CI, Security and Mobile journey tests must all pass for that exact
commit. Old tags can be dispatched using their own ref after confirming the
same conditions. The build audits its generated SBOM and checks the Android
inventory. Publishing verifies the downloaded candidate and its attestations.

After downloading a release, verify `SHA256SUMS` with
`shasum -a 256 -c SHA256SUMS`. Verify each asset's provenance with
`gh attestation verify api.jar --repo frankwyf/campus-shuttle` and compare the
reported source digest with the release tag. Repeat for each downloaded asset.

When rolling back to a server older than v0.3.0, stop all API instances
first, revoke all sessions in the database, and verify disabled accounts have
invalid password hashes before accepting traffic. Older servers do not enforce
the enabled flag. Retain the upgraded database and its migration history.


### Trusted proxy in the pilot

The pilot edge overwrites the incoming client-address header. The web proxy
accepts that header only from the edge address, and the API accepts one address
only from the configured web proxy. Direct API requests use the socket address.
Keep the API and web service off public networks.

The pilot service network defaults to `172.30.91.0/24` with edge, web and API
addresses `.2`, `.3` and `.4`. If this subnet conflicts with your network, set
`SHUTTLE_PILOT_SUBNET`, `SHUTTLE_PILOT_EDGE_IP`, `SHUTTLE_PILOT_WEB_IP` and
`SHUTTLE_PILOT_API_IP` consistently before creating the network. Addresses
behind the same NAT share a login allowance. The process also limits concurrent
logins. A different proxy topology needs its own trusted-address configuration
and verification.
