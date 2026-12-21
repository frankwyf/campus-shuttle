# Architecture

![System architecture](../../images/architecture.svg)

## Components

| Component | Responsibility |
| --- | --- |
| Vue workspace | Browser interface for passenger, dispatcher, inspector and observer tasks |
| Flutter client | Shared Android/iOS interface, including QR display and scanning |
| Spring Boot API | Authentication, role and object authorization, service planning, transactions and assistant |
| MySQL and Flyway | Relational state and versioned schema migrations |
| Synthetic experiments | Offline ETA and capacity evaluation with reproducible inputs |

The API is a modular monolith. Clients communicate with it using bearer tokens. The server checks ownership and assignments on each relevant request. The [OpenAPI contract](../../../server/src/main/resources/static/openapi.json) describes the HTTP surface.

## Data lifecycle

A reservation claims a unique seat in a transaction. Cancellation releases that claim. A ticket is a random, short-lived code stored as a hash and consumed during boarding. Request keys make retries safe when the original trip and seat match.

Calendars and exceptions produce trips from templates. Directed walking links and scheduled departures feed the planner. The simulator records delay and route progress. Stale observations fall back to scheduled arrival.

## Trust boundaries

Client input and model output are untrusted. Passwords, session tokens and ticket codes are stored as hashes. Observer access requires an active grant covering a booking on the requested trip. Inspectors can validate only assigned trips.

External model use is optional and read-only. See [AI and routing](ai.md) and [Operations](operations.md) for data and deployment boundaries.

## Further reading

[Technical architecture](../../architecture.md) · [Business flows](../../flows.md) · [Data handling](../../privacy.md)

---

[English](../en/architecture.md) · [简体中文](../zh-CN/architecture.md) · [日本語](../ja/architecture.md)
