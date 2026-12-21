# API guide

The API uses JSON over HTTP. Start the [local demo](getting-started.md) and inspect the [OpenAPI contract](http://localhost:8080/openapi.json) for complete schemas. Except for health and login, requests require a bearer session.

| Area | Endpoints | Access |
| --- | --- | --- |
| Session | `POST /api/login`, `POST /api/logout`, `GET /api/me` | Login returns a short-lived bearer token |
| Timetables | `GET /api/stops`, `GET /api/trips`, `GET /api/journeys`, `GET /api/journeys/options` | Authenticated users |
| Bookings | `GET/POST /api/bookings`, `DELETE /api/bookings/{id}`, `POST /api/bookings/{id}/ticket` | Passenger, owned bookings |
| Check-in | `POST /api/board` | Assigned inspector |
| Sharing | `GET/POST /api/grants`, `DELETE /api/grants/{observerId}`, `GET /api/observations` | Passenger grants, observer access |
| Operations | `GET/POST /api/routes`, `/api/vehicles`, `/api/calendars`, `/api/templates` | Dispatcher |
| Assistance | `POST /api/assistant` | Authenticated users, read-only |
| Incidents | `GET/POST /api/incidents`, `POST /api/incidents/{id}/acknowledge` | Passenger reports, dispatcher acknowledges |

Trip queries require a Unix timestamp in seconds as `from`. Journey queries take `origin`, `destination` and `departure` in seconds. Use a fresh request key for each booking intent and reuse it only for retries of that same intent. Never log bearer tokens or ticket codes.

Validation failures return 400, missing or expired sessions 401, forbidden actions 403, missing resources 404 and conflicting state 409. Inspect the response before retrying. See [business flows](flows.md) for state transitions.

---

[English](../en/api.md) · [简体中文](../zh-CN/api.md) · [日本語](../ja/api.md)
