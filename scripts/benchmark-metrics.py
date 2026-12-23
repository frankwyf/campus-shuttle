#!/usr/bin/env python3
"""Capture aggregate dispatcher metrics from the disposable benchmark API."""
import json
import os
from urllib.request import Request, urlopen

base = os.environ["BENCH_BASE"]
body = json.dumps({"username": os.environ.get("SHUTTLE_BENCH_DISPATCHER", "dispatcher"),
                   "password": os.environ["SHUTTLE_BENCH_PASSWORD"]}).encode()
with urlopen(Request(base + "/login", data=body, headers={"Content-Type": "application/json"}), timeout=30) as response:
    token = json.load(response)["token"]
with urlopen(Request(base + "/metrics", headers={"Authorization": "Bearer " + token}), timeout=30) as response:
    print(json.dumps(json.load(response), indent=2))
