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
