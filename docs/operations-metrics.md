# Runtime metrics and capacity

The dispatcher-only `GET /api/metrics` endpoint retains request counts,
duration totals and 429 counts for login, journeys, assistant and other
requests. It also reports model fallbacks and fixed operation distributions.
Keep this endpoint on the administrative network. The application is designed
for one instance, so counters and admission limits are local to the process.

| Operation | Unit | Meaning |
|---|---|---|
| PLAN_QUERY | ms | Timetable and walking-edge reads |
| PLAN_SOLVE | ms | Search over the loaded network |
| PUBLICATION_LOCK | ms | Waiting for the publication transaction lock |
| PLAN_CANDIDATES | records | Loaded trip count |
| PLAN_CAPACITY | events | Requests rejected by a planning budget |

Percentiles are upper bounds from fixed buckets. A null bound means there were
no observations or the percentile exceeded the largest bucket. CPU nanoseconds
are cumulative when supported by the JVM. Values reset when the process restarts.
No account IDs, ticket codes or question text are recorded in these metrics.

## Reproduce a disposable load test

Seed only an isolated synthetic database using
`python3 scripts/seed-planner-benchmark.py --confirm-synthetic --scenario dense`.
The script emits SQL for the database client. Repeat with a fresh database and
`--scenario cross-day` for a 48-hour spread. Set
`SHUTTLE_BENCH_PASSWORD` to the synthetic demo password and run
`python3 scripts/benchmark-http.py --workers 4 --queries 100`, then repeat with
`--workers 16`. The first pass and repeated passes share the same query seed.
They do not guarantee a cold database cache. Use `--import-csv` with a valid
synthetic CSV and a dispatcher demo account to overlap one import with queries.
The benchmark reports client peak RSS in platform-specific units. Collect server
RSS and database metrics separately. HTTP errors, including admission rejections,
are included in the error rate.

For a deployment decision, record hardware, database version, seed, query
scenario, server RSS, status counts and both runs. Inspect query plans before
adding indexes or snapshots. A snapshot would need invalidation on publication,
cancellation, rerouting and walking-edge updates.

## Local measurement

The [M16 results](measurements/m16-h2.json) record 40 queries per mode and
pass on Apple Silicon, Java 21 and a separate H2 TCP process. The network
contains 100 stops and 4,947 trips. Both dense and 48-hour scenarios were
measured with 4 and 16 workers. Server RSS excludes the separate H2 process.
The 16-worker runs encountered the eight-request admission limit. Their
latencies include rejected requests, so throughput cannot be read as successful
journeys per second. These measurements do not establish MySQL production capacity.

The results also include a dense run with a concurrent 100-row synthetic
publication at each worker count. Query and import completion overlap is
scheduled by the benchmark thread pool.
