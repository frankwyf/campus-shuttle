# Product overview

Campus Shuttle is a self-hosted workspace for organizations operating scheduled campus shuttles. It connects published service, passenger reservations and staffed check-in in one API-backed workflow.

![Passenger workspace](../../images/workspace.png)

## Who it helps

| Role | Main task | Outcome |
| --- | --- | --- |
| Passenger | Search a timetable, compare journeys and reserve a seat | A short-lived ticket and booking status |
| Dispatcher | Define routes and service dates, publish notices and review reports | A published timetable and an incident queue |
| Inspector | Validate a ticket for an assigned trip | A single boarding confirmation |
| Observer | View a passenger's explicitly shared booking status | Time-limited access that can be revoked |

## What to explore

- [Quick start](getting-started.md) runs a fictional campus locally.
- [Role walkthroughs](workflows.md) follow a reservation from publication to check-in.
- [Architecture](architecture.md) explains the clients, API and data boundaries.
- [AI and routing](ai.md) describes the local assistant and synthetic experiments.
- [Operations](operations.md) covers self-hosting and security responsibilities.
- [Business flow diagrams](flows.md) · [API guide](api.md) · [Release process](releases.md)
- [Contributing](contributing.md) covers development and checks.

- [Replacement and recovery](replacement-recovery.md)

## Deployment fit

Use the local demo to evaluate the workflow. A real deployment needs an identity and account lifecycle, TLS, backups, retention rules and operational monitoring. Live vehicle feeds, payments and app-store distribution are outside the current implementation. The screenshots and routes in this guide are synthetic.

![Product architecture](../../images/architecture.svg)

[v0.6.0 release notes](../../releases/v0.6.0-en.md)

[v0.7.0 candidate notes](../../releases/v0.7.0-en.md)

---

[English](../en/index.md) · [简体中文](../zh-CN/index.md) · [日本語](../ja/index.md)
