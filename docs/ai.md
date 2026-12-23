# AI and evaluation

## Read-only assistant

![Assistant data flow](images/assistant.svg)

![Local assistant with timetable sources](images/assistant-workspace.png)

The assistant recognizes supported English, Chinese and Japanese stop names and
service intents. Direction and time ambiguities request clarification. Structured
origin, destination, departure and zone fields support explicit confirmation.
Journey sources follow the planner's trip IDs, including walking-only results.

The optional model requires server configuration and a separate opt-in for each
request. It receives public trip IDs, stop names and times. It selects an
allowed display style and must return the exact known references. The server
renders the answer from its own facts. Invalid output, timeouts and provider
errors fall back to local facts. Questions, credentials and bookings remain local.
The [fixed evaluation](../server/src/test/resources/assistant-evaluation-v1.json)
checks 20 cases per language for intent, entities, time presence and exact
references. It measures the specified cases only.

## Time-aware goals and local model comparison

The goal resolver accepts explicit campus zones, today or tomorrow, a clock
time, and supported arrival deadlines. Unresolved local times, including
daylight-saving gaps and repeated times, require confirmation. The planner
checks the deadline and the API returns fresh seat and status evidence for
the client to review. Booking and replacement confirmation remain separate
authorized operations.

The [72 frozen goals](../server/src/test/resources/assistant-goals-v1.json)
are split by semantic family and language. The [rule results](../evals/v070-goal-rules.json)
and [v0.6.0 baseline](../evals/v060-goal-baseline.json) capture the fixed-clock
comparison. The [local model results](../evals/v070-local-model.json) record
the reviewed digest, parameters, latency and case outcomes. Rules classified
72 of 72 correctly. Qwen3 1.7B classified 23 with full synthetic questions
and 72 with a projection containing the rule classification. The latter has
no independent information for improvement. The 10-point gain gate failed,
so the goal path remains deterministic. These are classification results
for fixed examples and do not establish open-ended language accuracy.

To repeat the experiment, start the reviewed model on the local endpoint
described in the [English guide](guides/en/ai.md), then run
`python3 evals/goal_model.py --output /private/path/model-results.json`.
Keep the inference process isolated from application credentials and databases.
The optional external explanation path remains separately opt-in.

## ETA experiment

The live status endpoint uses a recent delay as a baseline and falls back to the schedule for stale observations. The separate experiment fits a small linear model on synthetic traffic and delay features. It splits by day into training, calibration and test sets and reports MAE, P90 absolute error, interval coverage and the stale fraction.

Run `python3 evals/experiments.py` to reproduce [the synthetic results](../evals/synthetic-results.json). These results describe the generated dataset only. Real-world deployment requires authorized data, drift monitoring and independent validation.

## Capacity experiment

The offline capacity planner enumerates small reserve fleets and returns the lowest-cost feasible subset for a supplied demand scenario. It does not modify schedules. Demand forecasting, vehicle availability and dispatcher approval must be integrated and validated before operational use.

The dispatcher workspace also shows advisory utilization signals based on current reservation counts. These signals require human review and do not change service.
