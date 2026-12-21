# Data handling

Accounts contain a username, role and password hash. Sessions and tickets store hashes of random tokens. Bookings contain account, trip, seat and state identifiers. Observer grants contain account identifiers, expiry and revocation state.

Incident reports contain a trip and a fixed category. Audit events contain actor and resource identifiers, event type and time. These records can still be personal data and require access controls and a retention policy.

Vehicle positions in the demo are interpolated from configured stop coordinates. The clients do not collect device GPS or biometric data. The optional model receives public stop names and timetable fields after opt-in. Account details, booking data and the original question stay local. Android QR scanning uses Google ML Kit. Google may receive performance and utilization information. See the [native dependency and privacy review](native-dependencies.md) for details.

Operators must define collection purposes, retention, deletion and access procedures before onboarding real users. Grant revocation immediately removes observer access. Account deletion and automated retention jobs require deployment-specific implementation.
