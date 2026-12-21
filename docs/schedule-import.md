# Import a synthetic timetable

Sign in as a dispatcher and open Operations. Create a route, vehicle and
calendar first. Their IDs are returned by the corresponding `GET /api/routes`,
`GET /api/vehicles` and `GET /api/calendars` endpoints. Use the calendar's
IANA time zone and a future active service date.

Paste a CSV with the exact header below, replacing the example IDs and date
with values from your installation.

```csv
route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date
example-route,example-vehicle,example-calendar,09:30,600,2099-05-12
```

Preview displays line errors before confirmation. Confirm publishes all valid
rows in one transaction. Retrying the same input creates no extra services.
A different duration for an occupied slot is rejected. Existing trips and
bookings are never edited by an import. The format accepts unquoted fields,
up to 500 rows and 128 KiB. Ambiguous or nonexistent daylight-saving times are
rejected. Split overnight services by their calendar's local departure date.

Passengers can search for a journey, choose a shuttle leg, select a seat and
reserve it. Each leg is booked separately. Walking legs cannot be reserved.
Get the ticket from My bookings and have an assigned inspector validate its
code for the matching trip. The web and mobile clients show times in the
device's local time zone. The mobile time picker also uses device local time.
