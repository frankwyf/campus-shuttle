# AI and journey planning

## Earliest arrival

The planner searches the next 48 hours of scheduled trips and directed walking links. It allows waiting and applies a two-minute transfer buffer after leaving the origin. Results contain the legs and arrival time. A missing route returns 404.

![Routing example](../../images/routing.svg)

The algorithm is deterministic. The test suite compares it with an independent enumeration on synthetic networks. Benchmark results depend on the machine and data size. Run the opt-in benchmark with `SHUTTLE_PLANNER_BENCHMARK=true mvn -Dtest=PlannerBenchmarkTest test` from `server/`.

## Comparing journeys

The planner offers earliest arrival and fewest transfers. Fewest transfers breaks ties by arrival time. A transfer is an additional shuttle boarding after the first, and walking adds no boarding. Both choices can return the same journey. The search is deterministic and separate from the optional language model.

## Read-only assistant

Ask about named stops, timetables or notices. The local assistant recognizes supported English, Chinese and Japanese queries and returns timetable records as sources. Mention two stops in travel order to request a journey. Ambiguous questions may need more detail.

![Assistant data boundary](../../images/assistant.svg)

The default provider needs no model key. An optional OpenAI provider requires `SHUTTLE_AI_KEY`, `SHUTTLE_AI_MODEL` and explicit user opt-in. It receives public schedule fields and stop names. It does not receive the original question, account details or bookings. A timeout, error or missing configuration falls back to the local response. Only validated references and display styles are accepted.

## ETA and capacity

The live status endpoint applies recent simulated delay and falls back to the schedule when an observation is older than 120 seconds. The separate ETA experiment trains and calibrates on different synthetic days and reports error and interval coverage.

Run `python3 evals/experiments.py` from the root to reproduce the [synthetic results](../../../evals/synthetic-results.json). The capacity experiment compares small reserve-fleet scenarios. It does not change a schedule. Real-world use needs authorized data, validation and dispatcher approval.

See the [technical evaluation notes](../../ai.md) for implementation details.

## Structured answers

The assistant distinguishes departures, arrivals and journeys. When direction
or local time is unclear, select **Specify journey details** and confirm stops
and a departure time. The response shows the resolved time and zone. An
explicit offset in an ISO timestamp is also supported. Model output is limited
to known trip IDs and a display style. Invalid output falls back to local facts.

The [frozen evaluation](../../../server/src/test/resources/assistant-evaluation-v1.json)
contains 20 cases per language. Tests check intent, stop IDs, time presence and
exact trip references. The earlier nine cases remain in the regression suite.
These fixtures cover defined examples and do not measure open-ended accuracy.

---

[English](../en/ai.md) · [简体中文](../zh-CN/ai.md) · [日本語](../ja/ai.md)
