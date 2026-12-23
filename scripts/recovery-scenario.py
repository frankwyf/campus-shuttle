#!/usr/bin/env python3
"""Exercise a disposable, normal-profile MySQL installation across recovery."""
import json
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

root = Path(os.environ["RECOVERY_DIR"])
base = "http://127.0.0.1:" + os.environ["RECOVERY_PORT"] + "/api"
password = os.environ["SHUTTLE_DRILL_PASSWORD"]


def request(path, data=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(base + path, headers=headers,
        data=None if data is None else json.dumps(data).encode())
    with urllib.request.urlopen(req, timeout=20) as response:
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


phase = sys.argv[1]
if phase == "seed":
    dispatcher = login("drill-dispatcher")
    accounts = {}
    for role in ("PASSENGER", "INSPECTOR", "OBSERVER"):
        accounts[role] = request("/accounts", {
            "username": "drill-" + role.lower(), "password": password, "role": role
        }, dispatcher)["id"]
    for name in ("Drill North", "Drill South"):
        request("/stops", {"name": name}, dispatcher)
    stops = {stop["name"]: stop["id"] for stop in request("/stops", token=dispatcher)}
    departure = int(time.time()) + 3600
    for vehicle in ("Drill A", "Drill B"):
        request("/trips", {"originId": stops["Drill North"], "destinationId": stops["Drill South"],
            "departure": departure, "arrival": departure + 600, "capacity": 4, "vehicle": vehicle}, dispatcher)
    trips = {trip["vehicle"]: trip["id"] for trip in request("/trips?from=" + str(departure - 1), token=dispatcher)}
    request("/assignments", {"inspectorId": accounts["INSPECTOR"], "tripId": trips["Drill A"]}, dispatcher)
    passenger = login("drill-passenger")
    inspector = login("drill-inspector")
    for seat in (1, 2):
        booking = request("/bookings", {"tripId": trips["Drill A"], "seat": seat, "requestKey": "drill-" + str(seat)}, passenger)
        if seat == 1:
            ticket = request("/bookings/" + booking["id"] + "/ticket", {}, passenger)
            request("/board", {"tripId": trips["Drill A"], "code": ticket["code"]}, inspector)
    request("/grants", {"observerName": "drill-observer", "expiresAt": departure + 3600}, passenger)
    request("/bookings", {"tripId": trips["Drill B"], "seat": 1, "requestKey": "drill-cancel"}, passenger)
    request("/trips/" + trips["Drill B"] + "/cancel", {"reason": "Restricted synthetic note", "category": "WEATHER"}, dispatcher)
    (root / "token").write_text(passenger)
    print("Normal-profile baseline seeded.")
elif phase in ("candidate", "rollback"):
    rejected("/me", token=(root / "token").read_text())
    passenger, observer, dispatcher = login("drill-passenger"), login("drill-observer"), login("drill-dispatcher")
    assert sorted(b["state"] for b in request("/bookings", token=passenger)) == ["BOARDED", "CANCELLED", "CONFIRMED"]
    assert request("/observations", token=observer)
    public = request("/trip-cancellations", token=passenger)
    assert public and all(c["reason"] != "Restricted synthetic note" for c in public)
    private = request("/dispatch/cancellations", token=dispatcher)
    assert any(c["reason"] == "Restricted synthetic note" for c in private)
    if phase == "candidate":
        account = request("/accounts", {"username": "disabled-drill", "password": password, "role": "PASSENGER"}, dispatcher)
        request("/accounts/" + account["id"] + "/disable", {}, dispatcher)
    else:
        rejected("/login", {"username": "disabled-drill", "password": password})
    print(phase + " state and session revocation verified.")
elif phase == "draft-seed":
    passenger = login("drill-passenger")
    booking = next(b for b in request("/bookings", token=passenger) if b["state"] == "CANCELLED")
    option = request("/bookings/" + booking["id"] + "/alternatives", token=passenger)[0]
    trips = [leg["tripId"] for leg in option["journey"]["legs"] if leg["tripId"]]
    draft = request("/bookings/" + booking["id"] + "/replacement-drafts", {"tripIds": trips}, passenger)
    (root / "draft-id").write_text(draft["id"])
    print("Candidate draft saved for recovery.")
elif phase in ("draft-restore", "draft-restart"):
    passenger = login("drill-passenger")
    draft = next(d for d in request("/replacement-drafts", token=passenger) if d["id"] == (root / "draft-id").read_text())
    if phase == "draft-restore":
        leg = draft["legs"][0]
        seat = request("/trips/" + leg["tripId"] + "/availability", token=passenger)["seats"][0]
        confirmed = request("/replacement-drafts/" + draft["id"] + "/legs/0/confirm", {"tripId": leg["tripId"], "seat": seat}, passenger)
        assert confirmed["legs"][0]["bookingState"] == "CONFIRMED"
    else:
        assert draft["legs"][0]["bookingState"] == "CONFIRMED"
    print(phase + " progress verified.")
else:
    raise SystemExit("Unknown scenario")
