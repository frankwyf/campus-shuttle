#!/usr/bin/env python3
"""Measure authenticated planning against a synthetic deployment."""
import argparse
import concurrent.futures
import json
import os
import random
import resource
import runpy
from pathlib import Path
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

summarize = runpy.run_path(str(Path(__file__).with_name("benchmark-stats.py")))["summarize"]

p = argparse.ArgumentParser()
p.add_argument("--base", default="http://127.0.0.1:8080/api")
p.add_argument("--queries", type=int, default=100)
p.add_argument("--workers", type=int, default=4)
p.add_argument("--seed", type=int, default=42)
p.add_argument("--passes", type=int, default=2, help="First pass and repeated queries")
p.add_argument("--departure-offset", type=int, default=0, help="Seconds after now")
p.add_argument("--departure-epoch", type=int, help="Fixed departure for paired baseline comparisons")
p.add_argument("--import-csv", type=Path, help="Optional synthetic CSV to confirm concurrently")
args = p.parse_args()
if not 1 <= args.workers <= 32 or not 1 <= args.queries <= 10000 or not 1 <= args.passes <= 5 or not 0 <= args.departure_offset <= 172800:
    p.error("workers must be 1–32 and queries 1–10000")
data = json.dumps({"username": os.environ.get("SHUTTLE_BENCH_USER", "passenger"),
                   "password": os.environ["SHUTTLE_BENCH_PASSWORD"]}).encode()
with urlopen(Request(args.base + "/login", data=data, headers={"Content-Type": "application/json"}), timeout=20) as r:
    token = json.load(r)["token"]
rng = random.Random(args.seed)
destinations = [rng.randrange(1, 100) for _ in range(args.queries)]
departure = args.departure_epoch if args.departure_epoch is not None else int(time.time()) + args.departure_offset
import_payload = None
if args.import_csv:
    def post(path, body, bearer=None):
        headers = {"Content-Type": "application/json"}
        if bearer: headers["Authorization"] = "Bearer " + bearer
        with urlopen(Request(args.base + path, data=json.dumps(body).encode(), headers=headers), timeout=60) as response:
            return json.load(response)
    dispatcher = post("/login", {"username": os.environ.get("SHUTTLE_BENCH_DISPATCHER", "dispatcher"),
        "password": os.environ["SHUTTLE_BENCH_PASSWORD"]})["token"]
    csv = args.import_csv.read_text()
    preview = post("/schedule-import/preview", {"csv": csv}, dispatcher)
    if preview["issues"]: raise SystemExit("Synthetic import preview rejected")
    import_payload = ({"csv": csv, "digest": preview["digest"]}, dispatcher)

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
    for run in range(args.passes):
        start = time.perf_counter()
        with concurrent.futures.ThreadPoolExecutor(args.workers) as pool:
            pending = None
            overlap = []
            if import_payload and mode == "journeys" and run == 0:
                def confirm():
                    try:
                        return {"status": 200, "result": post("/schedule-import/confirm", *import_payload)}
                    except HTTPError as error:
                        return {"status": error.code}
                with concurrent.futures.ThreadPoolExecutor(2) as publishers:
                    pending = [publishers.submit(confirm) for _ in range(2)]
                    results = list(pool.map(query, destinations))
                    overlap = [future.result() for future in pending]
            else:
                results = list(pool.map(query, destinations))
        elapsed = time.perf_counter() - start
        print(json.dumps({"mode": mode, "seed": args.seed, "pass": run + 1,
            "workers": args.workers, "queries": args.queries, "departureOffset": args.departure_offset, "departureEpoch": departure,
            "concurrentImport": bool(import_payload and mode == "journeys" and run == 0),
            "importResults": overlap,
            **summarize(results, elapsed),
            "clientMaxRss": resource.getrusage(resource.RUSAGE_SELF).ru_maxrss}))
