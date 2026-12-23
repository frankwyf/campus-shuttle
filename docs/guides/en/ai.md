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

## Time-aware goals and evidence

Use a named stop pair and an explicit time such as “tomorrow 08:40 from North Gate to Library, fewest transfers”. Select the campus time zone. Supported relative dates are today and tomorrow. An arrival deadline is checked against the bounded planner result. Unsupported dates, vague time windows, conflicting times, daylight-saving gaps and repeated local times require confirmation. A latest-departure request needs clarification. Structured departure, arrival deadline and stop selections can resolve an ambiguous goal. An explicit ISO offset must agree with the selected zone.

Each route leg shows its state, seat check time and evidence freshness. A recent delay can put a transfer below the two-minute buffer. Missing or stale observations fall back to the schedule after 120 seconds. Seat counts are snapshots. Continue to booking or start a replacement and confirm each segment yourself. Saved replacement progress can be resumed after sign-in.

The [frozen goals](../../../server/src/test/resources/assistant-goals-v1.json) and [rule results](../../../evals/v070-goal-rules.json) cover 24 cases per language. The [local model comparison](../../../evals/v070-local-model.json) records the digest, parameters and per-case outcomes. Rules scored 72/72, full questions 23/72 and the minimal projection 72/72. The projection contains the rule classification, so it supplies no independent improvement. The required 10 percentage point gain was not reached. No model was integrated into this goal path.

For a local comparison, run Ollama on 127.0.0.1:11439 with the pinned Qwen3 model and run `python3 evals/goal_model.py --output /private/path/model-results.json`. Review the [model license](https://huggingface.co/Qwen/Qwen3-1.7B/blob/main/LICENSE). The experiment sends synthetic prompts to the local process. Keep it isolated from database and session credentials. The existing external explanation option remains separately opt-in.

```mermaid
flowchart LR
  A[Passenger goal] --> B[Validate time and stops]
  B -->|Ambiguous| C[Confirm details]
  C --> B
  B --> D[Plan and check evidence]
  D --> E[Review transfer risk]
  E --> F[Open booking or replacement]
  F --> G[Passenger confirms each seat]
```

---

[English](../en/ai.md) · [简体中文](../zh-CN/ai.md) · [日本語](../ja/ai.md)
