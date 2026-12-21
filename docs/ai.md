# AI and evaluation

## Read-only assistant

![Assistant data flow](images/assistant.svg)

![Local assistant with timetable sources](images/assistant-workspace.png)

The assistant recognizes stop names and common English and Chinese timetable, cancellation and notice questions. Two named stops are sent to the deterministic journey planner in their order of appearance. Timetable entries and notices are returned as sources. Unrecognized questions ask for more specific input.

The default provider uses local data. An optional OpenAI integration can explain public timetable facts when `SHUTTLE_AI_KEY` and `SHUTTLE_AI_MODEL` are configured and the user opts in. Requests have a timeout and a per-account in-process limit. Provider errors fall back to the local answer. The model receives schedule fields and stop names. It has no write tools and does not receive the original question or account data. Generated text may contain errors, so the interface displays source records.

## ETA experiment

The live status endpoint uses a recent delay as a baseline and falls back to the schedule for stale observations. The separate experiment fits a small linear model on synthetic traffic and delay features. It splits by day into training, calibration and test sets and reports MAE, P90 absolute error, interval coverage and the stale fraction.

Run `python3 evals/experiments.py` to reproduce [the synthetic results](../evals/synthetic-results.json). These results describe the generated dataset only. Real-world deployment requires authorized data, drift monitoring and independent validation.

## Capacity experiment

The offline capacity planner enumerates small reserve fleets and returns the lowest-cost feasible subset for a supplied demand scenario. It does not modify schedules. Demand forecasting, vehicle availability and dispatcher approval must be integrated and validated before operational use.

The dispatcher workspace also shows advisory utilization signals based on current reservation counts. These signals require human review and do not change service.
