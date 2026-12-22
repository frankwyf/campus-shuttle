#!/usr/bin/env python3
"""Read-only check of a small synthetic GTFS-shaped mapping fixture."""
import json
from pathlib import Path


def seconds(value):
    h, m, s = map(int, value.split(":"))
    if h < 0 or not 0 <= m < 60 or not 0 <= s < 60:
        raise ValueError("Invalid time")
    return h * 3600 + m * 60 + s


def inspect(feed):
    routes = {r["route_id"] for r in feed["routes"]}
    days = {c["service_id"] for c in feed["calendar"]}
    results = []
    for trip in feed["trips"]:
        if trip["route_id"] not in routes or trip["service_id"] not in days:
            raise ValueError("Unknown route or service")
        stops = sorted((s for s in feed["stop_times"] if s["trip_id"] == trip["trip_id"]),
                       key=lambda s: s["stop_sequence"])
        if len(stops) != 2:
            results.append({"trip": trip["trip_id"], "review": "multi-stop"})
            continue
        start, end = seconds(stops[0]["departure_time"]), seconds(stops[1]["arrival_time"])
        if end <= start:
            raise ValueError("Invalid duration")
        if start >= 86400 or end >= 86400:
            results.append({"trip": trip["trip_id"], "review": "overnight"})
        else:
            results.append({"trip": trip["trip_id"], "origin": stops[0]["stop_id"],
                            "destination": stops[1]["stop_id"], "durationSeconds": end-start,
                            "review": "vehicle and seats required"})
    return results


if __name__ == "__main__":
    path = Path(__file__).resolve().parents[1] / "docs/fixtures/gtfs-mapping.json"
    print(json.dumps(inspect(json.loads(path.read_text())), indent=2))
