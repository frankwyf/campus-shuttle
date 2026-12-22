#!/usr/bin/env python3
"""Create an isolated synthetic schedule for overlapping import tests."""
import datetime
import json
import os
import sys
import urllib.request

base = os.environ["BENCH_BASE"]
password = os.environ["SHUTTLE_BENCH_PASSWORD"]

def post(path, body, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(base + path, data=json.dumps(body).encode(), headers=headers)
    with urllib.request.urlopen(req, timeout=30) as response:
        return json.loads(response.read() or b"null")

token = post("/login", {"username": "dispatcher", "password": password})["token"]
label = sys.argv[1]
route = post("/routes", {"name": "Benchmark " + label, "originId": "north", "destinationId": "south"}, token)
vehicle = post("/vehicles", {"name": "Benchmark " + label, "capacity": 20}, token)
date = (datetime.datetime.now(datetime.timezone.utc) + datetime.timedelta(days=2)).date().isoformat()
calendar = post("/calendars", {"name": "Benchmark " + label, "zone": "UTC",
    "startDate": date, "endDate": date, "weekdayMask": 127}, token)
print("route_id,vehicle_id,calendar_id,local_departure,duration_seconds,service_date")
print(",".join([route["id"], vehicle["id"], calendar["id"], "12:00", "600", date]))
