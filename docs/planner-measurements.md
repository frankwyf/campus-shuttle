# Planner measurements

All data is synthetic. Run the optional in-memory benchmark with
`SHUTTLE_PLANNER_BENCHMARK=true mvn -Dtest=PlannerBenchmarkTest test` in
`server`. It uses Java's thread allocation counter when supported. The seed is
42, with 100 stops, 4,947 trips, 20 warm-up and 100 measured queries per mode.
The following measurements were taken on an Apple Silicon development machine
with Java 21.0.13.1. They are observations, not service-level guarantees.

| Mode | Before p50 / p95 ms | After p50 / p95 ms | After p95 allocated bytes |
|---|---:|---:|---:|
| Single | 0.162 / 0.222 | 0.229 / 0.293 | 201,792 |
| Dual | 1.544 / 1.714 | 1.631 / 1.732 | 1,740,976 |

Both modes had zero no-route results. The small differences do not establish
an optimization benefit. The existing algorithm remains in use. Database
fetches are bounded to 20,000 trips and 10,000 walking edges. Search work and
multi-objective frontiers are also bounded. Exceeding a budget returns 503
rather than a partial journey.

## HTTP and MySQL

On the same development machine, an isolated MySQL 8.4 container and Java 21
served the seeded network with four concurrent workers and 100 queries per
mode. Requests include authentication, database reads and JSON serialization.

| Mode | p50 ms | p95 ms | Requests/s | Status |
|---|---:|---:|---:|---|
| Single | 18.796 | 36.322 | 186.90 | 100 × 200 |
| Dual | 19.100 | 27.671 | 210.42 | 100 × 200 |

For reproduction, start a disposable demo database and API, then pipe
`python3 scripts/seed-planner-benchmark.py --confirm-synthetic` into that
database's MySQL client. Set `SHUTTLE_BENCH_PASSWORD` to the synthetic demo
password and run `python3 scripts/benchmark-http.py --workers 4 --queries 100`.
Do not seed a shared database. The benchmark does not cover real fleet traffic
or multi-instance capacity. Repeat on the target hardware before setting SLOs.

## MySQL 8.4 synthetic capacity drill

Run `bash scripts/test-mysql-benchmark.sh /absolute/path/to/candidate.jar /tmp/campus-benchmark`
with Docker, Java 21 and Python. The script creates and removes a uniquely named
MySQL container. It uses seed 42, dense and cross-day timetables, 4 and 16
workers, and two overlapping confirmations of each synthetic import. Each mode
reports successful throughput and successful P50/P95/P99 separately from 429,
other HTTP errors and connection failures. The output includes query plans,
container memory, JVM heap information where available and runner details.

The drill also builds v0.5.0 and runs baseline and candidate read-only
queries sequentially on the same seeded database, fixed departure and runner.
The before and after dispatcher metric snapshots provide query and solve
duration totals and histogram bounds. Compare their differences for totals.
SQL plans use a real cursor from the seeded timetable.
The separate import runs exercise candidate writes under load. CI uploads the
aggregate `synthetic-mysql-benchmark` artifact. Compare runs
with matching hardware and seeds. A high rejection rate signals the configured
planning budget. These results do not establish production capacity. The
existing query and scheduling strategy remains in use until a measured change
also passes freshness checks after imports and cancellations.

## Passenger path comparison

The [paired synthetic runs](../evals/v070-passenger-paths.json) cover 12
scripted browser tasks across the three UI languages. Each starts in the
relevant workspace. Step counts exclude login and language selection. Page
changes count workspace transitions, including returning to bookings after a
replacement closes. Both versions completed 12 of 12. Cancellation and
rebooking went from four transitions to two, and the seat-race path went
from six to four. These scripted tasks use structured fields and synthetic
accounts. Across the 12 runs, elapsed P95 was 900 ms for v0.6.0 and 817 ms
for the candidate, including login. These small samples do not measure
unassisted user completion or establish a latency guarantee.

For a repeat, start a fresh demo API on loopback port 8080 and the matching
Web client on port 5173. Use the v0.6.0 checkout for the baseline and the
candidate checkout for the second run. Start each API with an isolated
in-memory demo database and the same synthetic `SHUTTLE_DEMO_PASSWORD`.
Install Web dependencies and Playwright Chromium in the candidate checkout.
From the candidate root, run the following once per matching service pair.
Stop both services and reset the database between runs.

```sh
node scripts/benchmark-passenger-paths.mjs baseline --confirm-synthetic /private/path/baseline.json
node scripts/benchmark-passenger-paths.mjs candidate --confirm-synthetic /private/path/candidate.json
python3 scripts/compare-passenger-paths.py /private/path/baseline.json /private/path/candidate.json
```

The script writes synthetic stops, trips and bookings. Never point it at a
shared or production database. It uses the host Chromium installed by
Playwright or the executable specified by `PLAYWRIGHT_CHROMIUM_EXECUTABLE`.
Elapsed times include login and depend on the host. The fixed-clock parser
evaluation is separate from the browser run, which uses relative live times.

## Bounded timetable and M27 measurement

New clients request up to 100 trips per page with a fixed starting time and a
departure/ID cursor. The legacy list retains its original response. Each page
excludes currently cancelled trips. Refresh to see changes inserted before the
cursor. Pages are not a database snapshot. The client offers an explicit load
and retry action.

The disposable MySQL drill now records the actual planner, available-seat
planner, legacy list and cursor SQL with EXPLAIN ANALYZE. It adds 50 synthetic
cancellations and 100 occupied seats, runs 4/8/16 workers twice, and compares
ordered IDs and response bytes for the legacy and paged lists. Compare the
first-page size and total transfer separately. Existing search and indexes
remain unchanged until repeated measurements support a change. The acceptance
criterion for pagination is identical ordered IDs on a stable timetable and a
smaller first response when more than 100 trips match. Capacity, latency and
memory measurements are runner-specific and need repeat runs on target hardware.

## Goal and disruption preview workload

The disposable MySQL drill compares the v0.6.0 planner with the candidate.
After the paired planner runs it exercises the candidate assistant and
read-only disruption preview with 4, 8 and 16 workers, 32 requests per mode.
The JSONL output separates successful latency, 429s and other errors and
records client peak RSS. The adjacent SQL files capture the MySQL global
Questions counter before and after the combined workload. Its delta includes
fixture setup, authentication and measurement statements, so it is not an
isolated per-request query count. JVM heap and MySQL container memory are
recorded by the enclosing drill. The preview fixture is removed before the
next scenario. Run the full drill with
`bash scripts/test-mysql-benchmark.sh /absolute/path/to/candidate.jar /private/output`.
Results depend on the runner and synthetic workload.
