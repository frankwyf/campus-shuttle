# Business flows

## Reservation and check-in

```mermaid
sequenceDiagram
  Passenger->>API: Reserve trip and seat with request key
  API->>Database: Lock trip and claim seat
  API->>Passenger: Return booking
  Passenger->>API: Request ticket
  API->>Database: Store short-lived ticket hash
  API->>Passenger: Return one-time code
  Assigned inspector->>API: Validate code for assigned trip
  API->>Database: Consume ticket
  API->>Assigned inspector: Confirm boarding
```

A repeated request key must match the original trip and seat. Cancellation releases the claim and invalidates the ticket. A boarded booking cannot be cancelled.

## Earliest arrival

![Routing](../../images/routing.svg)

The planner searches published trips and directed walking links over the next 48 hours. It allows waiting and adds a two-minute transfer buffer after leaving the origin. A missing route returns 404.

## Sharing and observation

```mermaid
flowchart TD
  A[Passenger grants time-limited access] --> B[API checks expiry and revocation]
  B --> C[Observer sees covered status]
  D[Passenger revokes access] --> B
```

## Assistant and fallback

![Assistant](../../images/assistant.svg)

Local intent recognition selects timetable and notice facts. Two named stops invoke the deterministic planner. An optional provider receives public schedule fields after opt-in. Missing configuration, timeouts or provider errors return a local answer. The assistant cannot change bookings or schedules.

## Service publication

```mermaid
flowchart LR
  A[Create route and vehicle] --> B[Define calendar and exceptions]
  B[Define calendar and exceptions] --> C[Create template]
  C[Create template] --> D[Publish service date]
  D[Publish service date] --> E[Book trip]
  E[Book trip] --> F[Report issue]
  F[Report issue] --> G[Review and acknowledge]
```

Publishing is idempotent per template and service date. A future trip can be rerouted before active bookings exist. Simulated observations older than 120 seconds fall back to scheduled arrival.

## Cancellation and rebooking

```mermaid
flowchart TD
  A[Dispatcher cancels a future trip] --> B[API invalidates unboarded tickets]
  B --> C[Passenger reviews own disruption]
  C --> D[Planner finds seats without holding them]
  D --> E[Passenger confirms each new booking]
```

AI may suggest a replacement using the same facts. It cannot reserve seats. A full or cancelled replacement requires a fresh search.

---

[English](../en/flows.md) · [简体中文](../zh-CN/flows.md) · [日本語](../ja/flows.md)
