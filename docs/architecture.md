# Architecture

## Components

![System architecture](images/architecture.svg)

```mermaid
flowchart LR
  W[Vue workspace] -->|Bearer API| A[Spring Boot API]
  M[Flutter client] -->|Bearer API| A
  A --> D[(MySQL)]
  A --> P[Journey planner]
  P --> D
  A --> H[Read-only assistant]
  H --> P
  H -. opt-in public facts .-> L[Optional model provider]
```

The API is a modular monolith. Authentication, transit transactions, service planning and the assistant have separate services. Flyway creates and upgrades the relational schema. The demo profile seeds synthetic accounts and a timetable. H2 is available for local tests and an in-memory demo.

## Goal and evidence boundary

```mermaid
flowchart LR
  C[Web or Flutter client] -->|Goal and optional confirmed fields| A[Authenticated API]
  A --> T[Time and stop validation]
  T -->|Clarification| C
  T --> P[Bounded journey planner]
  P --> E[Status and seat evidence]
  E -->|Read-only route references| C
  C -->|Explicit seat confirmation| B[Booking and replacement transactions]
  B --> D[(Database)]
  E --> D
```

The API resolves relative dates in the selected campus zone and checks arrival
deadlines against the planner result. Route evidence includes observation and
seat-check freshness. The optional model explanation remains a separate,
per-request consent path. The goal resolver uses rules after the local model
comparison failed its improvement gate. See [AI evaluation](ai.md).

## Roles

| Role | Capabilities |
| --- | --- |
| Passenger | View timetables, plan journeys, reserve and cancel seats, issue tickets, grant and revoke observation |
| Dispatcher | Create stops, routes, vehicles, calendars, exceptions and trips, publish notices, provision non-dispatcher accounts and assign inspectors |
| Inspector | Validate a short-lived, single-use ticket for an assigned trip |
| Observer | View status of bookings covered by an unexpired passenger grant |

Role checks run on the server. Booking ownership, inspector assignment and observer grants are checked for each relevant operation.

## Booking lifecycle

![Reservation and boarding](images/booking.svg)

```mermaid
stateDiagram-v2
  [*] --> CONFIRMED: reserve available seat
  CONFIRMED --> CANCELLED: owner cancels
  CONFIRMED --> BOARDED: assigned inspector validates ticket
```

A transaction locks the trip during reservation. A unique seat claim prevents duplicate allocation. The client supplies a request key for retries. Cancellation releases the claim. Ticket codes are random, stored as hashes and expire within five minutes or at departure. Boarding consumes the code.

## Service planning

A route connects two stops. A vehicle has a capacity. A calendar defines an IANA time zone, inclusive date range and weekday mask. Monday is bit 0 and Sunday is bit 6. Date exceptions override the calendar. A template combines a route, vehicle, calendar, local departure and duration. Publishing a template for a date creates at most one trip. A nonexistent local time during a daylight-saving transition is rejected. An ambiguous time uses the earlier offset.

One-off trips can also be created directly. Walking connections are directed and must be added in both directions when appropriate.

## Journey planning

![Earliest-arrival example](images/routing.svg)

The planner searches a 48-hour timetable with a time-dependent earliest-arrival algorithm. Waiting is allowed. A two-minute transfer buffer applies after leaving the origin. Walking edges can be combined with scheduled trips. The result includes each leg and its arrival time. Equal arrivals use stable stop ordering. No route produces a 404 response.

## Telemetry

The simulator records a delay, route progress and observation timestamp. When both stops have coordinates, the API interpolates a position along the straight line between them. The web workspace displays a schematic without external map tiles. A status response uses the delay while the observation is at most 120 seconds old and falls back to the scheduled arrival otherwise. The simulator does not collect device GPS coordinates. A dispatcher can reroute a future trip before any active booking exists. Rerouting clears its previous observation. A production location feed needs a separate authenticated ingestion and privacy design.

## Incident handling

A passenger can report a structured issue for a booked trip. Request keys deduplicate retries. Dispatchers review and acknowledge the durable queue, and the passenger can refresh the status. The demo does not provide emergency dispatch or external push delivery.

See [Business flows](flows.md) for request sequences, sharing, assistant fallback and delivery.
