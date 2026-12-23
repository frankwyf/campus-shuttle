#!/usr/bin/env python3
"""Measure goal and disruption-preview requests on a disposable synthetic API."""
import argparse
import concurrent.futures
import json
import os
import resource
import runpy
import time
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

summarize = runpy.run_path(str(Path(__file__).with_name("benchmark-stats.py")))["summarize"]
parser = argparse.ArgumentParser()
parser.add_argument("--confirm-synthetic", action="store_true", required=True)
parser.add_argument("--origin", default="bench-s000")
parser.add_argument("--destination", default="bench-s001")
args = parser.parse_args()
base = os.environ["BENCH_BASE"]
password = os.environ["SHUTTLE_BENCH_PASSWORD"]


def request(path, body, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    with urlopen(Request(base + path, data=json.dumps(body).encode(), headers=headers), timeout=60) as response:
        data = response.read()
        return json.loads(data) if data else None


passenger = request("/login", {"username": "passenger", "password": password})["token"]
dispatcher = request("/login", {"username": "dispatcher", "password": password})["token"]
now = int(time.time())
trips = []
for offset in (3600, 4200, 4800):
    request("/trips", {"originId": args.origin, "destinationId": args.destination,
        "departure": now + offset, "arrival": now + offset + 300, "capacity": 3,
        "vehicle": "Synthetic goal benchmark"}, dispatcher)
with urlopen(Request(base + "/trips?from=" + str(now),
                     headers={"Authorization": "Bearer " + dispatcher}), timeout=60) as response:
    created = {trip["departure"]: trip["id"] for trip in json.load(response)
               if trip["vehicle"] == "Synthetic goal benchmark"}
trips = [created[now + offset] for offset in (3600, 4200, 4800)]
request("/bookings", {"tripId": trips[0], "seat": 1, "requestKey": "synthetic-goal-" + str(now)}, passenger)
request("/trips/" + trips[0] + "/cancel", {"reason": "Synthetic", "category": "OTHER"}, dispatcher)
payloads = {
    "goal": ("/assistant", {"question": "Plan a journey", "language": "en", "allowExternal": False,
        "originId": args.origin, "destinationId": args.destination, "departure": now, "zone": "UTC"}, passenger),
    "preview": ("/insights/disruption-preview", {"cancelledTripId": trips[0], "serviceStart": now,
        "serviceEnd": now + 86400, "candidateTripIds": [trips[1]], "extraTripId": trips[2]}, dispatcher),
}

for mode, (path, body, token) in payloads.items():
    def measure(_):
        started = time.perf_counter()
        try:
            request(path, body, token)
            status = 200
        except HTTPError as error:
            status = error.code
        except OSError:
            status = 0
        return (time.perf_counter() - started) * 1000, status

    for workers in (4, 8, 16):
        started = time.perf_counter()
        with concurrent.futures.ThreadPoolExecutor(workers) as pool:
            results = list(pool.map(measure, range(32)))
        print(json.dumps({"mode": mode, "workers": workers, "requests": len(results),
            "clientMaxRss": resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,
            **summarize(results, time.perf_counter() - started)}), flush=True)
