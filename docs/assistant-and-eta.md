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

The original nine-case regression remains in place. The v1 evaluation checks
intent, stop IDs, time presence and exact source IDs across 60 cases. The v2
holdout uses a fixed UTC clock and asserts exact epoch and zone for explicit
next-day and daylight-saving offsets. Conflicting offsets and incomplete clock
times require clarification.

| Language | v1 intent and entities | v1 exact references | v2 time and zone | v2 clarification |
|---|---:|---:|---:|---:|
| English | 20/20 | 20/20 | 6/6 | 2/2 |
| Simplified Chinese | 20/20 | 20/20 | 6/6 | 2/2 |
| Japanese | 20/20 | 20/20 | 6/6 | 2/2 |

These counts describe the assertions when the test passes. The v1 fallback
provider and source assertions cover all 20 cases per language. The v2 set
contains four journeys and two clarifications per language. The fixtures are
synthetic and do not establish general language accuracy.

A passenger can request a read-only replacement suggestion with a booking ID.
The server checks ownership and uses the same available-seat planner as the
rebooking flow. No model call or reservation occurs in this path. The passenger
confirms each new seat through the booking API.

## Synthetic ETA experiment

Run `python3 evals/experiments.py --routes` to reproduce
[`evals/route-results.json`](../evals/route-results.json). The evaluation
compares scheduled time, recent delay and a linear model across stable, drift
and sparse scenarios. Training and calibration use earlier service days on
routes 0–2. Route 3 is held out, and all routes are evaluated on days 48–59.
The report includes MAE, P90 absolute error and interval coverage by route.
The preregistered gate requires MAE no worse than recent delay, P90 within
110% of recent delay and coverage of at least 80% for every scenario and the
unseen route. The synthetic gate currently fails. Observations older than
120 seconds fall back to the schedule. The model remains experimental and is excluded from live predictions. Synthetic
performance cannot establish real-world accuracy or data rights.

## Verifiable recommendations

Journey and replacement answers include both planning objectives, arrival,
transfer counts and ordered legs. Each leg contains the timetable IDs and times,
a seat state and the available-seat count observed during the response. Walking
legs have no trip ID or seat count. The Web and mobile clients offer a fresh
seat check for each shuttle leg. Availability can change before confirmation.
These recommendations are read-only and never reserve seats.

The frozen `assistant-evidence-holdout.json` adds four synthetic cases per
language covering a midnight transfer, a shared station alias, an unreachable
destination and a cancelled booking. Run
`mvn -Dtest=AssistantEvidenceTest,AssistantFactsTest test` in `server`.
The evidence test reports case counts, intent/time/fact/reference/clarification
checks, local response counts and elapsed microseconds by language. The older
60-case provider-stub comparison separately checks unchanged sources and
fallback. These small synthetic sets do not establish model quality or
real-world accuracy. External model selection remains opt-in and bounded to
public timetable facts. The live ETA stays deterministic.
