# 002 GTFS mapping boundary

## Decision

Keep the internal two-stop service model and explicit service-date publication.
Evaluate GTFS using a read-only synthetic mapping before considering an importer.

## Mapping

GTFS routes and trips identify a route and a scheduled trip. Ordered stop times
can describe more than two stops. Calendars and calendar dates describe service
days and exceptions. Times may extend beyond 24:00 on the service day. The
current template supports a local departure and a duration between two stops.
A multi-stop trip needs an explicit segment and through-ride design.

Vehicle capacity and numbered seats require a separate operator mapping.
Do not infer capacity or seat identity from GTFS route or trip identifiers.
Preserve the service date and agency time zone when designing overnight support.
The fixture check reports unsupported cases for review and never writes the database.

## Consequences

The project has no GTFS import endpoint. A future importer needs agency and
time-zone validation, service-day conversion, stable IDs, handling of multi-stop
and frequency services, and rights to use the feed. Test the mapping with
operator-approved examples before making a delivery commitment.

Reference [GTFS Schedule Reference](https://gtfs.org/documentation/schedule/reference/).
