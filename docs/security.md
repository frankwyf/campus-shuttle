# Security and privacy

## Trust boundaries

Clients are untrusted. The API authenticates bearer tokens, checks roles and verifies object ownership or assignment. The database stores password hashes, token hashes and ticket hashes. The model provider is an optional external boundary.

## Controls

- Passwords use BCrypt with a 12-round work factor. Sessions expire after one hour and can be revoked by logout.
- Login attempts are limited per remote address in process memory. A multi-instance deployment needs a shared rate limiter and trusted proxy configuration.
- Browser tokens stay in memory. Clients never use authentication cookies. The mobile client also keeps tokens in memory.
- Reservation, cancellation and boarding use database transactions and uniqueness constraints.
- Observer grants expire within 24 hours and can be revoked by the passenger. Trip status requires an active grant covering a booking on that trip. Inspectors can view status only for assigned trips.
- Audit events record actor and resource identifiers without passwords, tokens or ticket codes.
- Model calls are disabled by default. Explicit client opt-in and server configuration are required. The original question, account details, bookings and vehicle labels are excluded from the model payload.
- Local Compose credentials are generated into a mode-0600 file excluded from Git. Demo services bind to loopback.

## CSRF boundary

The API is stateless and authenticates only an explicit Bearer header. Login returns a token in JSON and does not set an authentication cookie. CORS allows the configured web origin and does not allow credentials. The bearer-only `/api/**` routes are exempt from CSRF checks. Other routes retain Spring’s default CSRF protection. Regression tests cover cookie-only requests, login cookies and cross-origin preflight. If cookie, HTTP Basic or other browser-managed authentication is introduced, reassess CSRF protection before enabling it.

## Deployment review

Use TLS at the edge, restrict database access, rotate credentials, configure trusted proxies and apply resource limits. Use a secret manager for runtime configuration. Establish backup encryption, retention and restoration tests. Review access logs and operational monitoring for personal data. Set up shared rate limits and session controls before scaling horizontally.

The demo has no real location ingestion or payment data. A production feed needs authentication, data minimization, retention rules and consent review. The current audit table is not tamper-evident. Define retention and access policies before handling real users.

## Reporting

Use GitHub private vulnerability reporting when enabled. Include a minimal synthetic reproduction and impact. Avoid posting credentials, personal data or exploit details in public issues.

The security workflow queries OSV using public dependency names and versions. It also runs dependency review and CodeQL where the repository supports those features. The CycloneDX inventory excludes native platform transitive dependencies. The separate [Android inventory](native-dependencies.md) records the resolved release graph and its available license declarations.
