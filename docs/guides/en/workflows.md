# Role walkthroughs

These steps use the local demo described in [Quick start](getting-started.md). Sign out before changing roles, or use separate browser sessions. The mobile client shares the API and supports ticket QR display and scanning.

## Passenger

1. Open **Overview** to inspect upcoming trips, the schematic network and notices.
2. In **Journey planner**, select origin, destination and departure time. The result lists legs and arrival time. Select **Earliest arrival** or **Fewest transfers** to compare the suggested journeys.
3. In **My bookings**, choose a trip and seat. A successful reservation appears in the booking list.
4. Select **Get ticket** when ready. The code expires within five minutes or at departure, whichever comes first. Requesting a new code invalidates the previous one.
5. Cancel a confirmed booking to release the seat. A boarded booking cannot be cancelled.

Use **Report a trip issue** for a booked trip and select a category. The dispatcher can acknowledge it, and the passenger can refresh the status. This queue is unsuitable for emergency response.

## Inspector

Open **Check in** and enter the trip ID and ticket code supplied by the passenger. The server checks the inspector's assignment and consumes the code once. The mobile client can scan the QR instead of typing the code. An expired, reused or mismatched code cannot board a passenger.

## Dispatcher

1. Open **Operations** and add stops, routes and vehicles as needed.
2. Create a service calendar with an IANA time zone, date range and weekdays. Add date exceptions for changes.
3. Create a trip template with a route, vehicle, calendar, local departure and duration. Select a service date and publish the day. Repeating publication for the same template and date is idempotent.
4. Assign inspectors to trips, publish notices and acknowledge reviewed incidents.
5. Use trip operations to update simulated delay and progress. Rerouting is limited to future trips without active bookings.

Walking connections are directional. Add both directions when appropriate. Capacity signals summarize current reservations and require human review.

## Observer

The passenger grants an observer access for one hour under **Share journey status**. The observer opens **Shared journeys** to view covered status. The passenger can revoke the grant at any time. Expired or revoked grants do not authorize another request.

![Reservation lifecycle](../../images/booking.svg)

For the server-side sequence and other flows, see [Business flows](../../flows.md).

## Account and trip changes

Dispatchers can disable eligible accounts and reset passwords. Both revoke
existing sessions. Historical bookings and audit records remain. Resetting
your own password requires signing in again.

To cancel a future trip, select it in **Trip operations**, enter a reason and
confirm. Confirmed bookings become cancelled and their tickets expire
immediately. Boarded records remain. Passengers refresh bookings to see the
reason and can select another available trip. Seat availability is advisory
until the reservation succeeds.

---

[English](../en/workflows.md) · [简体中文](../zh-CN/workflows.md) · [日本語](../ja/workflows.md)
