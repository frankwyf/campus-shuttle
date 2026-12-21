# Campus Shuttle

<p align="center">
  <img src="docs/images/hero.svg" alt="Campus Shuttle — a synthetic shuttle route schematic" width="100%">
</p>

<p align="center">
  <a href="README.zh-CN.md">简体中文</a> ·
  <a href="docs/product.md">Product guide</a> ·
  <a href="docs/architecture.md">Architecture</a> ·
  <a href="docs/development.md">Development</a> ·
  <a href="docs/security.md">Security</a> ·
  <a href="LICENSE">MIT license</a>
</p>

A self-hosted workspace for campus transit. Passengers plan journeys and reserve seats, inspectors validate tickets, and dispatchers manage service. A Vue web workspace and a Flutter Android/iOS client use the same Spring Boot API.

![Passenger workspace showing synthetic service timetables](docs/images/workspace.png)

## Try it locally

Install Docker with Compose, Python 3 and Make. From the repository root run

```sh
make demo
```

Open [localhost:5173](http://localhost:5173). Use the `SHUTTLE_DEMO_PASSWORD` value from the generated local `.env` with `passenger`, `dispatcher`, `inspector` or `observer`. The API contract is at [localhost:8080/openapi.json](http://localhost:8080/openapi.json). The demo binds to loopback and uses fictional data.

1. Sign in as the passenger, plan a journey and reserve a seat.
2. Request a ticket from My bookings. Sign in as the assigned inspector in another client to check it in.
3. Explore service calendars, notices and incident review as the dispatcher. An observer can see bookings covered by an active passenger grant.

Use `make stop` to stop services while retaining the database. See [Operations](docs/operations.md) for reset and recovery guidance.

## Explore the product

| Journey planning | Operations |
| --- | --- |
| ![Journey planner with an earliest-arrival result](docs/images/planner.png) | ![Dispatcher service management workspace](docs/images/operations.png) |
| Timetable-aware routing with walking links and a transfer buffer. | Routes, vehicles, calendars, publishing and incident review. |

The optional assistant grounds responses in local timetable facts. It works without a model key. External model calls require server configuration and user opt-in. The ETA and capacity experiments use synthetic data and remain advisory.

![Read-only assistant data flow](docs/images/assistant.svg)

## How it works

![Architecture showing clients, API, database and optional model boundary](docs/images/architecture.svg)

The modular API enforces role and object authorization. MySQL stores schedules and transactional seat claims. Flyway manages schema changes. Android and iOS share Flutter application code.

| Component | Location |
| --- | --- |
| API, migrations and tests | [server/](server/) |
| Web workspace | [web/](web/) |
| Android and iOS client | [mobile/](mobile/) |
| Synthetic AI experiments | [evals/](evals/) |
| Product showcase | [site/](site/) |
| Guides and diagrams | [docs/](docs/) |

## Documentation

- [Product roles and walkthrough](docs/product.md) · [Business flows](docs/flows.md)
- [Architecture and decisions](docs/architecture.md) · [Routing and assistant evaluation](docs/ai.md)
- [Development setup](docs/development.md) · [Testing](docs/testing.md) · [AI-assisted contributions](AGENTS.md)
- [Security](docs/security.md) · [Data handling](docs/privacy.md) · [Operations](docs/operations.md)
- [Release process](docs/release.md) · [Roadmap](docs/roadmap.md) · [Contributing](CONTRIBUTING.md)

## Scope and security

The demo uses synthetic stops, accounts and vehicle observations. Live telemetry, payments, store distribution and production identity federation require separate integrations. A public deployment needs TLS, secret management, shared rate limits and a deployment-specific review. Report vulnerabilities through [SECURITY.md](SECURITY.md).

## License

[MIT](LICENSE). Third-party notices are in [THIRD_PARTY.md](THIRD_PARTY.md).
