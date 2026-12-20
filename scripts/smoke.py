#!/usr/bin/env python3
"""Exercise a fresh, disposable demo instance. Creates and boards one booking."""
import argparse
import json
import time
import urllib.request
import uuid
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("--url", default="http://127.0.0.1:8080")
parser.add_argument("--env", default=".env")
args = parser.parse_args()
env = dict(line.split("=", 1) for line in Path(args.env).read_text().splitlines() if "=" in line)
base = args.url.rstrip("/") + "/api"


def request(path, method="GET", body=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(base + path, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=15) as response:
        content = response.read()
        return json.loads(content) if content else None


for attempt in range(30):
    try:
        request("/health")
        break
    except OSError:
        if attempt == 29:
            raise
        time.sleep(1)

tokens = {}
try:
    for role in ("passenger", "dispatcher", "inspector", "observer"):
        tokens[role] = request("/login", "POST", {"username": role, "password": env["SHUTTLE_DEMO_PASSWORD"]})["token"]
    passenger, dispatcher = tokens["passenger"], tokens["dispatcher"]
    trips = request("/trips?from=" + str(int(time.time())), token=passenger)
    assert request("/stops", token=passenger)
    booking = request("/bookings", "POST", {"tripId": trips[0]["id"], "seat": 1, "requestKey": str(uuid.uuid4())}, passenger)
    assert request("/observations", token=tokens["observer"])
    incident = request("/incidents", "POST", {"tripId": trips[0]["id"], "category": "SERVICE_ISSUE", "requestKey": str(uuid.uuid4())}, passenger)
    request("/incidents/" + incident["id"] + "/acknowledge", "POST", token=dispatcher)
    assert any(i["id"] == incident["id"] and i["state"] == "ACKNOWLEDGED" for i in request("/incidents", token=passenger))
    ticket = request("/bookings/" + booking["id"] + "/ticket", "POST", token=passenger)
    request("/board", "POST", {"tripId": trips[0]["id"], "code": ticket["code"]}, tokens["inspector"])
    assert any(b["id"] == booking["id"] and b["state"] == "BOARDED" for b in request("/bookings", token=passenger))
    assert request("/assistant", "POST", {"question": "North Gate to South Hall", "allowExternal": False}, passenger)["journey"]
    assert request("/insights/capacity", token=dispatcher)
    assert request("/trips/" + trips[0]["id"] + "/status", token=passenger)["predictedArrival"]
    print("Demo HTTP smoke passed.")
finally:
    for token in tokens.values():
        request("/logout", "POST", token=token)
