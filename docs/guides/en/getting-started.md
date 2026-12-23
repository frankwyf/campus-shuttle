# Quick start

## Start a local demo

Install Docker with Compose, Python 3 and Make. Clone the public repository and run the following from its root.

```sh
git clone https://github.com/frankwyf/campus-shuttle.git
cd campus-shuttle
make demo
```

The first build downloads images and dependencies. The command creates a local `.env` with random demo credentials and starts MySQL, the API and the web workspace. Keep that file private. Existing values are preserved.

Open [localhost:5173](http://localhost:5173). Read `SHUTTLE_DEMO_PASSWORD` from the local file and sign in with one of these usernames.

| Username | Use it for |
| --- | --- |
| `passenger` | Plan, reserve, cancel and share a booking |
| `dispatcher` | Manage service and review incidents |
| `inspector` | Validate an assigned trip's ticket |
| `observer` | View actively shared booking status |

The API health endpoint is [localhost:8080/api/health](http://localhost:8080/api/health). The [OpenAPI contract](http://localhost:8080/openapi.json) describes request and response shapes. Ports are bound to the local machine.

## First journey

1. Sign in as `passenger` and open **Journey planner**.
2. Choose a departure and two stops, then select **Find earliest arrival**.
3. Open **My bookings**, select an upcoming trip and seat, then reserve.
4. Select **Get ticket**. In a separate client, sign in as `inspector` and enter the trip ID and ticket code under **Check in**.
5. Refresh the passenger's bookings to see the boarding state.

See the [role walkthroughs](workflows.md) for sharing and service publishing.

## Recover from a cancelled trip

As dispatcher, cancel a future trip with a confirmed booking. Sign back in as the passenger, open **My bookings** and select **Find replacement**. Review the sources in the assistant or choose a replacement in the planner. Confirm each seat separately. Availability can change before confirmation. See the [cancellation flow](flows.md#cancellation-and-rebooking).

## Stop or reset

```sh
make stop
```

This retains the demo database. To start with a fresh fictional timetable, first confirm the volume contains only disposable demo data, then run `docker compose down -v` and `make demo`. The seed creates trips relative to the first startup, so an old retained volume can have no upcoming trips.

## Troubleshooting

- **Port already in use** · Stop the conflicting local service or change the loopback port mapping in `compose.yaml`.
- **Login fails after editing .env** · Database credentials are initialized with the volume. Coordinate credential rotation with the database owner or reset a disposable demo volume.
- **No upcoming trips** · Check the retained volume's dates and use the dispatcher to publish a new service date.
- **Startup fails** · Inspect `docker compose ps` and `docker compose logs server`. Review logs before sharing them.

---

[English](../en/getting-started.md) · [简体中文](../zh-CN/getting-started.md) · [日本語](../ja/getting-started.md)
