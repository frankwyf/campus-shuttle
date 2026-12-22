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

## ETA experiment

The live status endpoint uses a recent delay as a baseline and falls back to the schedule for stale observations. The separate experiment fits a small linear model on synthetic traffic and delay features. It splits by day into training, calibration and test sets and reports MAE, P90 absolute error, interval coverage and the stale fraction.

Run `python3 evals/experiments.py` to reproduce [the synthetic results](../evals/synthetic-results.json). These results describe the generated dataset only. Real-world deployment requires authorized data, drift monitoring and independent validation.

## Capacity experiment

The offline capacity planner enumerates small reserve fleets and returns the lowest-cost feasible subset for a supplied demand scenario. It does not modify schedules. Demand forecasting, vehicle availability and dispatcher approval must be integrated and validated before operational use.

The dispatcher workspace also shows advisory utilization signals based on current reservation counts. These signals require human review and do not change service.
