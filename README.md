# Campus Shuttle

A self-hosted campus transit workspace for planning journeys, reserving seats and managing shuttle service. The project includes a Java API, a Vue web workspace and a Flutter client for Android and iOS.

![Synthetic demo workspace](docs/images/overview.png)

## Quick start

Install Docker with Compose, Python 3 and Make, then run

```sh
make demo
```

Open [the local workspace](http://localhost:5173). The generated `.env` contains the local demo password. Sign in as `passenger`, `dispatcher`, `inspector` or `observer` using that password. The API contract is available at [openapi.json](http://localhost:8080/openapi.json).

Reserve a seat as the passenger, request a ticket, and use the assigned inspector account to check it in. The mobile client displays tickets as QR codes. The dispatcher can register vehicles, create routes and calendars, publish service days and issue notices. The observer sees only journeys shared by the passenger.

`make stop` stops the services and preserves the database volume. Demo timetables are created relative to the first database startup. To reset demo data, explicitly remove the Compose volume after checking that it contains only disposable data.

## Project layout

| Directory | Purpose |
| --- | --- |
| `server/` | Spring Boot API, database migrations and integration tests |
| `web/` | Vue and TypeScript workspace |
| `mobile/` | Flutter Android and iOS client |
| `evals/` | Reproducible synthetic prediction and capacity experiments |
| `docs/` | Architecture, security, development and release guides |

## Learn more

- [Product guide](docs/product.md)
- [Architecture and product behavior](docs/architecture.md)
- [Development and testing](docs/development.md)
- [Security and privacy](docs/security.md)
- [AI and evaluation](docs/ai.md)
- [Operations](docs/operations.md)
- [Data handling](docs/privacy.md)
- [Testing](docs/testing.md)
- [Release process](docs/release.md)
- [Contributing](CONTRIBUTING.md)

## Scope

The bundled data and telemetry are synthetic. Live vehicle feeds, payment processing, production identity federation and store distribution require separate integrations and review. The local demo is intended for loopback access. A public deployment needs TLS, operational controls and a deployment-specific security review.

## License

The proposed license is [MIT](LICENSE).
