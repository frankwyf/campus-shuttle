#!/usr/bin/env python3
"""Synthetic API assertions for the isolated MySQL recovery drill."""
import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path

root = Path(os.environ["RECOVERY_DIR"])
password = os.environ["SHUTTLE_DEMO_PASSWORD"]
base = "http://127.0.0.1:" + os.environ["RECOVERY_PORT"] + "/api"

def request(path, data=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(base + path, headers=headers,
        data=None if data is None else json.dumps(data).encode())
    with urllib.request.urlopen(req, timeout=15) as response:
        return json.loads(response.read() or b"null")

def login(name):
    return request("/login", {"username": name, "password": password})["token"]

def rejected(path, data=None, token=None):
    try:
        request(path, data, token)
    except urllib.error.HTTPError as error:
        assert error.code == 401, error.code
    else:
        raise AssertionError("Expected authentication rejection")

if sys.argv[1] == "seed":
    passenger, inspector, dispatcher = login("passenger"), login("inspector"), login("dispatcher")
    for seat in (1, 2):
        booking = request("/bookings", {"tripId": "trip-1", "seat": seat, "requestKey": "drill-" + str(seat)}, passenger)
        if seat == 1:
            ticket = request("/bookings/" + booking["id"] + "/ticket", {}, passenger)
            request("/board", {"tripId": "trip-1", "code": ticket["code"]}, inspector)
    request("/trips/trip-3/cancel", {"reason": "Restricted synthetic note"}, dispatcher)
    (root / "token").write_text(passenger)
    print("Baseline seeded with boarding, reservation, grant and cancellation.")
elif sys.argv[1] == "candidate":
    rejected("/me", token=(root / "token").read_text())
    passenger, observer, dispatcher = login("passenger"), login("observer"), login("dispatcher")
    assert sorted(b["state"] for b in request("/bookings", token=passenger)) == ["BOARDED", "CONFIRMED"]
    assert request("/observations", token=observer)
    public = request("/trip-cancellations", token=passenger)
    assert any(c["tripId"] == "trip-3" and c["reason"] == "Service disruption" for c in public)
    private = request("/dispatch/cancellations", token=dispatcher)
    assert any(c["reason"] == "Restricted synthetic note" for c in private)
    account = request("/accounts", {"username": "disabled-drill", "password": password, "role": "PASSENGER"}, dispatcher)
    request("/accounts/" + account["id"] + "/disable", {}, dispatcher)
    print("Candidate migration and restored session revocation verified.")
elif sys.argv[1] == "rollback":
    rejected("/login", {"username": "disabled-drill", "password": password})
    passenger = login("passenger")
    assert sorted(b["state"] for b in request("/bookings", token=passenger)) == ["BOARDED", "CONFIRMED"]
    assert request("/observations", token=login("observer"))
    assert all(c["reason"] != "Restricted synthetic note" for c in request("/trip-cancellations", token=passenger))
    print("Baseline rollback verified after cancellation-note reconciliation.")
else:
    raise SystemExit("Unknown scenario")
