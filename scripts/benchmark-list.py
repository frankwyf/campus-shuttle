#!/usr/bin/env python3
"""Compare legacy and paged timetable responses on the same synthetic database."""
import json
import os
import time
import urllib.parse
import urllib.request

base = os.environ["BENCH_BASE"]
start = int(time.time())
login = urllib.request.Request(base + "/login", data=json.dumps({
    "username": "passenger", "password": os.environ["SHUTTLE_BENCH_PASSWORD"]
}).encode(), headers={"Content-Type": "application/json"})
with urllib.request.urlopen(login, timeout=30) as response:
    token = json.load(response)["token"]
def get(path):
    request = urllib.request.Request(base + path, headers={"Authorization": "Bearer " + token})
    with urllib.request.urlopen(request, timeout=30) as response:
        body = response.read()
        return json.loads(body), len(body)

tick = time.perf_counter()
legacy, legacy_bytes = get("/trips?from=" + str(start))
legacy_ms = (time.perf_counter()-tick)*1000
tick = time.perf_counter()
page, first_bytes = get("/trips/page?from=" + str(start))
items, total_bytes, pages = page["items"][:], first_bytes, 1
while page["next"]:
    cursor = page["next"]
    page, size = get("/trips/page?" + urllib.parse.urlencode({
        "from": start, "afterDeparture": cursor["departure"], "afterId": cursor["id"]}))
    items.extend(page["items"])
    total_bytes += size
    pages += 1
assert [t["id"] for t in items] == [t["id"] for t in legacy]
assert len({t["id"] for t in items}) == len(items)
print(json.dumps({"rows": len(items), "pages": pages, "legacyBytes": legacy_bytes,
    "firstPageBytes": first_bytes, "allPagesBytes": total_bytes,
    "legacyMs": round(legacy_ms,3), "allPagesMs": round((time.perf_counter()-tick)*1000,3),
    "sameOrderedIds": True}))
