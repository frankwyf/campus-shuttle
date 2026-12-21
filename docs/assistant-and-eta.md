# Assistant and ETA evaluation

The assistant accepts an optional `language` of `en`, `zh-CN` or `ja`.
Older clients may omit it and receive script-based language detection. Japanese
kanji-only queries benefit from an explicit language. Dispatchers can add
localized aliases through `POST /api/stops/{id}/aliases` with `language`
and `alias`. Shared aliases trigger a clarification response. A journey's
source records come directly from its trip IDs, including trips beyond 24 hours.
The planner may also return walking legs without a trip source.

External explanations remain opt-in and read-only. The provider receives
public timetable fields and referenced stop names and IDs. Questions,
credentials, accounts and bookings stay local. Responses are bounded and
timeouts or invalid responses fall back to the timetable. Local HTTP stubs
exercise success, failure, oversized responses and timeouts in tests.

The frozen regression fixture covers three cases per language. The
`AssistantFactsTest` assertions provide the following results when the test
passes.

| Language | Expected intent | Journey source IDs match | Next-service sources present |
|---|---:|---:|---:|
| English | 3/3 | 1/1 | 1/1 |
| Simplified Chinese | 3/3 | 1/1 | 1/1 |
| Japanese | 3/3 | 1/1 | 1/1 |

The next-service check verifies that sources are present. It does not assess
their ranking. The fixture is useful for regression detection and cannot
establish general language accuracy.

## Synthetic ETA experiment

Run `python3 evals/experiments.py --routes` to reproduce
[`evals/route-results.json`](../evals/route-results.json). The evaluation
compares scheduled time, recent delay and a linear model across stable, drift
and sparse scenarios. Training and calibration use earlier service days on
routes 0–2. Route 3 is held out, and all routes are evaluated on days 48–59.
The report includes MAE, P90 absolute error and interval coverage by route.
Observations older than 120 seconds fall back to the schedule. The model
remains experimental and is excluded from live predictions. Synthetic
performance cannot establish real-world accuracy or data rights.
