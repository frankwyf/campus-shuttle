#!/usr/bin/env python3
"""Measure authenticated planning against a synthetic deployment."""
import argparse
import concurrent.futures
import json
import os
import random
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

p = argparse.ArgumentParser()
p.add_argument("--base", default="http://127.0.0.1:8080/api")
p.add_argument("--queries", type=int, default=100)
p.add_argument("--workers", type=int, default=4)
p.add_argument("--seed", type=int, default=42)
args = p.parse_args()
if not 1 <= args.workers <= 32 or not 1 <= args.queries <= 10000:
    p.error("workers must be 1–32 and queries 1–10000")
data = json.dumps({"username": os.environ.get("SHUTTLE_BENCH_USER", "passenger"),
                   "password": os.environ["SHUTTLE_BENCH_PASSWORD"]}).encode()
with urlopen(Request(args.base + "/login", data=data, headers={"Content-Type": "application/json"}), timeout=20) as r:
    token = json.load(r)["token"]
rng = random.Random(args.seed)
destinations = [rng.randrange(1, 100) for _ in range(args.queries)]
departure = int(time.time())
for mode in ("journeys", "journeys/options"):
    def query(dest):
        start = time.perf_counter()
        try:
            with urlopen(Request(f"{args.base}/{mode}?origin=bench-s000&destination=bench-s{dest:03d}&departure={departure}",
                                 headers={"Authorization": "Bearer " + token}), timeout=20) as response:
                response.read()
                status = response.status
        except HTTPError as error:
            status = error.code
        except OSError:
            status = 0
        return (time.perf_counter() - start) * 1000, status
    start = time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(args.workers) as pool:
        results = list(pool.map(query, destinations))
    elapsed = time.perf_counter() - start
    latencies = sorted(t for t, _ in results)
    statuses = {}
    for _, status in results: statuses[status] = statuses.get(status, 0) + 1
    print(json.dumps({"mode": mode, "seed": args.seed, "workers": args.workers, "queries": args.queries,
        "p50_ms": round(latencies[(len(latencies)-1)//2], 3),
        "p95_ms": round(latencies[min(len(latencies)-1, int(len(latencies)*.95))], 3),
        "requests_per_second": round(len(results)/elapsed, 2), "statuses": statuses}))
