# Business flows

These diagrams describe the synthetic workspace and its server-side controls. Regenerate the original SVG illustrations with `python3 scripts/generate-diagrams.py`. The Mermaid diagrams below are editable in GitHub.

## Goal to booking

```mermaid
sequenceDiagram
  actor P as Passenger
  participant C as Web or mobile client
  participant A as Authenticated API
  participant D as Database
  P->>C: Enter goal and campus zone
  C->>A: Request read-only assistance
  A->>A: Validate time and stops
  alt Details are ambiguous
    A-->>C: Clarification and bounded choices
    P->>C: Confirm details
    C->>A: Submit structured fields for validation
  end
  A->>D: Read timetable, status and seat evidence
  A-->>C: Route references and freshness
  P->>C: Open booking or replacement
  C->>A: Refresh authorized details
  P->>C: Confirm a seat
  C->>A: Request booking or segment confirmation
  A->>D: Recheck and commit transaction
```

Assistance cannot write bookings. The client clears its temporary goal context
when the account or API instance changes or the user signs out. Saved replacement
drafts remain available to their owner after signing in again.

## Dispatcher disruption preview

```mermaid
flowchart LR
  D[Dispatcher] -->|Authenticated preview request| A[Role check]
  A --> V[Validate service window and candidate trips]
  V --> R[Read affected bookings and free seats]
  R --> S[Compare bounded allocations]
  S --> D
  P[Passenger or observer] -->|Denied| A
```

The preview returns aggregate counts and allocations. It does not reserve seats,
publish trips or cancel service. Dispatchers review actual changes through the
existing authorized publication and cancellation workflows.

## Reservation and check-in

![Reservation lifecycle](images/booking.svg)

```mermaid
sequenceDiagram
  actor P as Passenger
  participant A as API
  participant D as Database
  actor I as Assigned inspector
  P->>A: Reserve trip, seat, request key
  A->>D: Lock trip and claim unique seat
  D-->>A: Confirmed booking
  A-->>P: Booking
  P->>A: Request ticket for owned booking
  A->>D: Store short-lived ticket hash
  A-->>P: One-time ticket code
  I->>A: Validate code for assigned trip
  A->>D: Lock booking and consume ticket
  A-->>I: Boarding confirmed
```

A repeated request key must match the original trip and seat. Conflicts return a failure without allocating a second seat. Cancellation releases the claim and invalidates the ticket. A boarded booking cannot be cancelled.

## Earliest arrival

![Illustrative transfer versus direct service](images/routing.svg)

The planner searches the next 48 hours of published trips and directed walking links. It permits waiting and applies a two-minute transfer buffer after leaving the origin. A missing route returns 404. The diagram uses illustrative times and the same transfer rule.

## Sharing and observation

```mermaid
flowchart TD
  P[Passenger] --> G[Grant observer access with expiry]
  G --> A[API checks observer, expiry and revocation]
  A --> B[Return covered bookings and trip status]
  P --> R[Revoke grant]
  R --> A
  A -->|No active grant| N[No shared status]
```

An observer can request status only for a trip with a confirmed or boarded booking covered by an active grant. Inspector status access is limited to assigned trips. Passengers and dispatchers can view the public service status. Grant revocation applies on the next request.

## Assistant and fallback

![Assistant flow](images/assistant.svg)

Local intent recognition selects timetable and notice facts. Two named stops invoke the deterministic planner. An optional provider receives public schedule fields after per-request opt-in and selects known references and a display style. The server renders the facts. Missing configuration, timeouts and provider errors return a local answer. The assistant cannot modify bookings or schedules.

## Operations and incident review

```mermaid
flowchart LR
  R[Create route and vehicle] --> C[Define calendar and exceptions]
  C --> T[Create trip template]
  T --> P[Publish service date]
  P --> S[Passenger books trip]
  S --> I[Report structured issue]
  I --> Q[Dispatcher reviews and acknowledges]
```

Publishing is idempotent per template and service date. A future trip can be rerouted before active bookings exist. Simulated observations older than 120 seconds fall back to scheduled arrival.

## Delivery

```mermaid
flowchart LR
  B[Focused branch] --> P[Pull request]
  P --> C[CI and security checks]
  C --> M[Reviewed merge]
  M --> T[Version tag]
  T --> R[Manual release workflow]
  R --> V[Verify assets and checksums]
```

The release and showcase workflows require maintainer action. See [Release process](release.md).

## Service publication and cancellation

![Service lifecycle](images/publication.svg)

Manual publication and CSV confirmation share a transaction lock and
service-slot validation. A slot consists of route, vehicle, calendar, local
departure and service date. Ambiguous or missing local times require a new
time selection. A cancelled trip is excluded from planning and new bookings.

```mermaid
sequenceDiagram
  actor D as Dispatcher
  participant A as API
  participant DB as Database
  D->>A: Cancel future trip with reason
  A->>DB: Lock trip and confirmed bookings
  A->>DB: Record cancellation and revoke tickets
  A->>DB: Release confirmed seat claims and audit
  A-->>D: Cancellation confirmed
```

Boarded bookings remain in the history. Passengers can refresh their bookings
to see the cancellation reason and choose another trip.

## Resuming a replacement

A passenger selects a suggested journey and confirms each available seat in order. The server saves the draft and its confirmed booking IDs under the passenger account. A lost confirmation response can be retried with the same seat, and signing in again restores progress. A seat is held only after confirmation. If a later segment fills, the passenger can replan the remaining route while retaining confirmed segments. The API checks the requested trip ID on confirmation to prevent stale screens from booking a changed segment. Closing a draft never cancels a booking.

```mermaid
sequenceDiagram
  participant P as Passenger
  participant A as API
  participant D as Database
  P->>A: Select suggested replacement
  A->>D: Save draft and per-leg keys
  P->>A: Confirm first seat
  A->>D: Book and record confirmation in one transaction
  P->>A: Reload drafts after reconnect
  A->>D: Read confirmed bookings
  P->>A: Confirm next seat or close draft
```
