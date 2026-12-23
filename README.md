<p align="center">
  <img src="docs/images/hero.svg" alt="Campus Shuttle route schematic" width="100%">
</p>

<h1 align="center">Campus Shuttle</h1>
<p align="center">A self-hosted workspace for campus transit planning, reservations and service operations.</p>
<p align="center">
  <a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a>
</p>
<p align="center">
  <a href="https://github.com/frankwyf/campus-shuttle/actions/workflows/ci.yml"><img src="https://github.com/frankwyf/campus-shuttle/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://github.com/frankwyf/campus-shuttle/actions/workflows/security.yml"><img src="https://github.com/frankwyf/campus-shuttle/actions/workflows/security.yml/badge.svg" alt="Security"></a>
  <a href="https://github.com/frankwyf/campus-shuttle/releases"><img src="https://img.shields.io/github/v/release/frankwyf/campus-shuttle" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue" alt="MIT license"></a>
</p>

<p align="center"><a href="https://frankwyf.github.io/campus-shuttle/">Interactive product showcase ↗</a></p>

Campus Shuttle brings passengers, dispatchers and inspectors into one workflow. Explore a timetable, plan an earliest-arrival journey, reserve a seat and validate a short-lived ticket. A Vue workspace and a shared Flutter Android/iOS client use the same Spring Boot API.

![Passenger workspace with a synthetic service network and timetable](docs/images/workspace.png)

## See the product

| Journey planning | Service operations |
| --- | --- |
| ![Journey planner](docs/images/planner.png) | ![Dispatcher workspace](docs/images/operations.png) |
| Compare scheduled trips and walking connections. | Manage routes, calendars, service notices and incidents. |

| Passenger assistant | Service editor |
| --- | --- |
| ![Assistant workspace](docs/images/assistant-workspace.png) | ![Service editor](docs/images/service-editor.png) |
| Ask about public timetable facts and inspect the sources. | Prepare and publish service templates with explicit dates. |

| Reservation workspace | Import preview |
| --- | --- |
| ![Reservation workspace](docs/images/reservation-workspace.png) | ![Import preview](docs/images/import-preview.png) |

The assistant works locally by default. An optional model can select a display style for verified public schedule facts after opt-in. ETA and capacity experiments use synthetic data and remain advisory.

## Get started

Install Docker with Compose, Python 3 and Make. From the repository root run

```sh
make demo
```

Open [localhost:5173](http://localhost:5173). Use the generated local `.env` value `SHUTTLE_DEMO_PASSWORD` with `passenger`, `dispatcher`, `inspector` or `observer`. The API contract is at [localhost:8080/openapi.json](http://localhost:8080/openapi.json). Services bind to loopback.

Try a passenger reservation and ticket, then sign in as the assigned inspector in another client. A dispatcher can review incidents and publish service. An observer sees only actively shared bookings. Stop services with `make stop` to retain the database.

## Documentation

| Start here | Guide |
| --- | --- |
| Evaluate the product | [Product overview](docs/guides/en/index.md) · [Role walkthroughs](docs/guides/en/workflows.md) |
| Run a local demo | [Quick start](docs/guides/en/getting-started.md) |
| Understand the system | [Architecture](docs/guides/en/architecture.md) · [Business flows](docs/guides/en/flows.md) |
| Explore AI and routing | [AI and evaluation](docs/guides/en/ai.md) |
| Operate a deployment | [Operations and security](docs/guides/en/operations.md) |
| Contribute | [Developer guide](docs/guides/en/contributing.md) · [Release process](docs/guides/en/releases.md) |

![System architecture](docs/images/architecture.svg)

## Scope

The demo uses fictional stops, accounts and simulated vehicle observations. Live telemetry, payments, production identity federation and store distribution require separate integrations. Review [security](docs/security.md) and [data handling](docs/privacy.md) before handling real users. Report vulnerabilities through [SECURITY.md](SECURITY.md).

## Project

[Roadmap](docs/roadmap.md) · [Contributing](CONTRIBUTING.md) · [Code of conduct](CODE_OF_CONDUCT.md) · [Changelog](CHANGELOG.md) · [MIT license](LICENSE) · [Third-party notices](THIRD_PARTY.md)

For a complete synthetic timetable import and booking walkthrough, see [Schedule import](docs/schedule-import.md).

[v0.3.0 release notes](docs/releases/v0.3.0-en.md)

[v0.7.0 candidate notes](docs/releases/v0.7.0-en.md) · [Goal and evidence guide](docs/guides/en/ai.md#time-aware-goals-and-evidence)

[v0.6.0 release notes](docs/releases/v0.6.0-en.md) · [v0.4.0 pilot candidate notes](docs/releases/v0.4.0-en.md)

[Disruption and rebooking](docs/guides/en/flows.md#cancellation-and-rebooking)
