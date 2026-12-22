#!/usr/bin/env python3
"""Emit SQL for a disposable synthetic benchmark database."""
import argparse
import random
import time
p = argparse.ArgumentParser()
p.add_argument("--confirm-synthetic", action="store_true", required=True)
p.add_argument("--start", type=int, default=None)
p.add_argument("--scenario", choices=("dense", "cross-day"), default="dense")
args = p.parse_args()
rng = random.Random(42)
start = args.start if args.start is not None else int(time.time()) + 600
print("START TRANSACTION;")
for i in range(100):
    print(f"INSERT INTO stops(id,name) VALUES ('bench-s{i:03d}','Synthetic benchmark {i}');")
for i in range(5000):
    a, b = rng.randrange(100), rng.randrange(100)
    departure = start + rng.randrange(172800 if args.scenario == "cross-day" else 7200)
    duration = 60 + rng.randrange(600)
    if a == b: continue
    print(f"INSERT INTO trips(id,origin_id,destination_id,departure,arrival,capacity,vehicle) VALUES ('bench-t{i:05d}','bench-s{a:03d}','bench-s{b:03d}',{departure},{departure+duration},20,'Synthetic');")
print("COMMIT;")
