#!/usr/bin/env python3
"""Generate the checked-in HTTP contract without external dependencies."""
import json
from pathlib import Path

root = Path(__file__).resolve().parent.parent
ref = lambda name: {"$ref": "#/components/schemas/" + name}
string = {"type": "string"}
integer = {"type": "integer", "format": "int64"}
boolean = {"type": "boolean"}
def obj(**fields):
    return {"type": "object", "properties": fields, "required": list(fields), "additionalProperties": False}
def array(item):
    return {"type": "array", "items": item}
def nullable(item):
    return {"anyOf": [item, {"type": "null"}]}

schemas = {
    "Account": obj(id=string, username=string, role=string),
    "LoginRequest": obj(username=string, password=string),
    "AccountState": obj(id=string, username=string, role=string, enabled=boolean),
    "PasswordResetRequest": obj(password=string),
    "Login": obj(token=string, account=ref("Account"), expiresAt=integer),
    "AccountRequest": obj(username=string, password=string, role={"type": "string", "enum": ["PASSENGER", "OBSERVER", "INSPECTOR"]}),
    "Stop": obj(id=string, name=string, latitude=nullable({"type": "number"}), longitude=nullable({"type": "number"})),
    "StopRequest": obj(name=string, latitude=nullable({"type": "number"}), longitude=nullable({"type": "number"})),
    "TripCursor": obj(departure=integer, id=string),
    "TripPage": obj(items=array(ref("Trip")), next=nullable(ref("TripCursor"))),
    "Trip": obj(id=string, originId=string, destinationId=string, departure=integer, arrival=integer, capacity=integer, vehicle=string),
    "TripRequest": obj(originId=string, destinationId=string, departure=integer, arrival=integer, capacity=integer, vehicle=string),
    "Booking": obj(id=string, tripId=string, seat=integer, state=string),
    "Disruption": obj(bookingId=string, tripId=string, originId=string, destinationId=string, departure=integer, category=string, reason=string, cancelledAt=integer),
    "DraftRequest": obj(tripIds={**array(string), "minItems": 1, "maxItems": 16}),
    "ConfirmLegRequest": obj(tripId=string, seat=integer),
    "DraftLeg": obj(position=integer, tripId=string, bookingId=nullable(string), bookingState=nullable(string), seat=nullable(integer)),
    "Remaining": obj(origin=string, destination=string, departure=integer, options=array(ref("JourneyOption"))),
    "Draft": obj(id=string, originalBookingId=string, closed=boolean, legs=array(ref("DraftLeg"))),
    "BookingRequest": obj(tripId=string, seat=integer, requestKey=string),
    "Ticket": obj(code=string, expiresAt=integer),
    "BoardRequest": obj(tripId=string, code=string),
    "Notice": obj(id=string, body=string, createdAt=integer),
    "NoticeRequest": obj(body=string),
    "Grant": obj(observerId=string, observerName=string, expiresAt=integer),
    "GrantRequest": obj(observerName=string, expiresAt=integer),
    "Observation": obj(passengerId=string, tripId=string, state=string, observedAt=nullable(integer)),
    "Leg": obj(tripId=nullable(string), origin=string, destination=string, departure=integer, arrival=integer),
    "Journey": obj(arrival=integer, legs=array(ref("Leg"))),
    "JourneyOption": obj(objective=string, transfers=integer, journey=ref("Journey")),
    "Question": {**obj(question=string, allowExternal=boolean, language={"type": "string", "enum": ["en", "zh-CN", "ja"]},
                        originId=nullable(string), destinationId=nullable(string), departure=nullable(integer), zone=nullable(string), bookingId=nullable(string), arriveBy=nullable(integer)),
                 "required": ["question", "allowExternal"]},
    "Resolution": obj(intent=string, origin=nullable(string), destination=nullable(string), departure=nullable(integer), zone=nullable(string), arriveBy=nullable(integer), objective=nullable(string), clarification=nullable(string), candidates=array(string), departureLocal=nullable(string), arriveByLocal=nullable(string)),
    "Evidence": obj(tripId=nullable(string), origin=string, destination=string, departure=integer, arrival=integer,
                    state=string, availableSeats=nullable(integer), checkedAt=integer, observedAt=nullable(integer),
                    freshness=string, estimatedArrival=integer, transferRisk=boolean, departureLocal=nullable(string), arrivalLocal=nullable(string), checkedAtLocal=nullable(string)),
    "Recommendation": obj(objective=string, transfers=integer, arrival=integer, legs=array(ref("Evidence"))),
    "Answer": obj(recommendations=array(ref("Recommendation")), text=string, sources=array(ref("Trip")), provider=string, journey=nullable(ref("Journey")), notices=array(ref("Notice")), resolution=nullable(ref("Resolution"))),
    "TripCancellation": obj(tripId=string, reason=string, createdAt=integer, category=string),
    "TripCancelRequest": {**obj(reason=string, category={"type": "string", "enum": ["VEHICLE", "WEATHER", "OPERATIONS", "OTHER"]}), "required": ["reason"]},
    "Availability": obj(state=string, availableSeats=integer, seats=array(integer)),
    "TripStatus": obj(tripId=string, scheduledArrival=integer, predictedArrival=integer, observedAt=nullable(integer), stale=boolean, delaySeconds=integer, latitude=nullable({"type": "number"}), longitude=nullable({"type": "number"})),
    "DelayRequest": obj(seconds=integer, progress=nullable({"type": "number"})),
    "RerouteRequest": obj(destinationId=string, arrival=integer),
    "AssignmentRequest": obj(inspectorId=string, tripId=string),
}
schemas.update({
    "Incident": obj(id=string, tripId=string, category=string, state=string, createdAt=integer, acknowledgedAt=nullable(integer)),
    "IncidentRequest": obj(tripId=string, category=string, requestKey=string),
    "CapacitySignal": obj(tripId=string, reserved=integer, capacity=integer, utilization={"type": "number"}, suggestion=string),
    "Route": obj(id=string, name=string, originId=string, destinationId=string),
    "RouteRequest": obj(name=string, originId=string, destinationId=string),
    "Vehicle": obj(id=string, name=string, capacity=integer),
    "VehicleRequest": obj(name=string, capacity=integer),
    "Calendar": obj(id=string, name=string, zone=string, startDate=string, endDate=string, weekdayMask=integer),
    "CalendarRequest": obj(name=string, zone=string, startDate=string, endDate=string, weekdayMask=integer),
    "ExceptionRequest": obj(date=string, enabled=boolean),
    "Template": obj(id=string, routeId=string, vehicleId=string, calendarId=string, localDeparture=string, durationSeconds=integer),
    "TemplateRequest": obj(routeId=string, vehicleId=string, calendarId=string, localDeparture=string, durationSeconds=integer),
    "PublishRequest": obj(date=string),
    "ImportPreviewRequest": obj(csv=string),
    "ImportConfirmRequest": obj(csv=string, digest=string),
    "ImportIssue": obj(line=integer, message=string),
    "ImportPreview": obj(digest=string, rows=integer, issues=array(ref("ImportIssue"))),
    "ImportResult": obj(digest=string, rows=integer, created=integer),
    "FootpathRequest": obj(originId=string, destinationId=string, seconds=integer),
})
schemas.update({
    "PreviewRequest": obj(cancelledTripId=string, serviceStart=integer, serviceEnd=integer,
                          candidateTripIds=array(string), extraTripId=nullable(string)),
    "Allocation": obj(tripId=string, seats=integer),
    "Scenario": obj(covered=integer, remaining=integer, allocations=array(ref("Allocation"))),
    "DisruptionPreview": obj(cancelledTripId=string, serviceStart=integer, serviceEnd=integer,
                             affected=integer, current=ref("Scenario"), withExtra=ref("Scenario")),
})
schemas["Question"]["required"] = ["question", "allowExternal"]
schemas["AliasRequest"] = obj(language={"type": "string", "enum": ["en", "zh-CN", "ja"]}, alias=string)
schemas["StopRequest"]["required"] = ["name"]
schemas["DelayRequest"]["required"] = ["seconds"]
paths = {}
def endpoint(path, method, result=None, body=None, query=(), public=False, role=None):
    params = [{"name": p, "in": "path", "required": True, "schema": string}
              for p in __import__("re").findall(r"\{([^}]+)\}", path)]
    params += [{"name": name, "in": "query", "required": True, "schema": schema} for name, schema in query]
    op = {"operationId": method + "_" + path.strip("/").replace("/", "_").replace("{", "").replace("}", ""),
          "responses": {"200": {"description": "Success"}}}
    if result is not None:
        op["responses"]["200"]["content"] = {"application/json": {"schema": result}}
    if body:
        op["requestBody"] = {"required": True, "content": {"application/json": {"schema": ref(body)}}}
    if params: op["parameters"] = params
    if public: op["security"] = []
    if role: op["description"] = "Requires the " + role + " role."
    for code in ["400", "401", "403", "404", "409", "429"]:
        op["responses"][code] = {"description": "Request rejected"}
    paths.setdefault("/api" + path, {})[method] = op

endpoint("/ready", "get", obj(status=string), public=True)
endpoint("/metrics", "get", role="DISPATCHER")
endpoint("/schedule-import/preview", "post", ref("ImportPreview"), "ImportPreviewRequest", role="DISPATCHER")
endpoint("/schedule-import/confirm", "post", ref("ImportResult"), "ImportConfirmRequest", role="DISPATCHER")
endpoint("/health", "get", obj(status=string), public=True)
endpoint("/login", "post", ref("Login"), "LoginRequest", public=True)
endpoint("/logout", "post")
endpoint("/me", "get", ref("Account"))
endpoint("/accounts", "get", array(ref("AccountState")), role="DISPATCHER")
endpoint("/accounts/{id}/disable", "post", role="DISPATCHER")
endpoint("/accounts/{id}/reset-password", "post", body="PasswordResetRequest", role="DISPATCHER")
endpoint("/accounts", "post", ref("Account"), "AccountRequest", role="DISPATCHER")
endpoint("/inspectors", "get", array(ref("Account")), role="DISPATCHER")
endpoint("/stops", "get", array(ref("Stop")))
endpoint("/stops/{id}/aliases", "post", body="AliasRequest", role="DISPATCHER")
endpoint("/stops", "post", body="StopRequest", role="DISPATCHER")
endpoint("/trips/page", "get", ref("TripPage"), query=(("from", integer),))
paths["/api/trips/page"]["get"]["parameters"] += [
    {"name": name, "in": "query", "required": False, "schema": schema}
    for name, schema in [("afterDeparture", integer), ("afterId", string),
                          ("limit", {"type": "integer", "minimum": 1, "maximum": 200, "default": 100})]]
endpoint("/trips", "get", array(ref("Trip")), query=(("from", integer),))
endpoint("/trips", "post", body="TripRequest", role="DISPATCHER")
endpoint("/trip-cancellations", "get", array(ref("TripCancellation")))
endpoint("/dispatch/cancellations", "get", array(ref("TripCancellation")), role="DISPATCHER")
endpoint("/trips/{id}/availability", "get", ref("Availability"))
endpoint("/trips/{id}/cancel", "post", body="TripCancelRequest", role="DISPATCHER")
endpoint("/trips/{id}/status", "get", ref("TripStatus"))
endpoint("/trips/{id}/simulate", "post", body="DelayRequest", role="DISPATCHER")
endpoint("/trips/{id}/reroute", "post", body="RerouteRequest", role="DISPATCHER")
endpoint("/journeys", "get", ref("Journey"), query=(("origin", string), ("destination", string), ("departure", integer)))
endpoint("/journeys/options", "get", array(ref("JourneyOption")), query=(("origin", string), ("destination", string), ("departure", integer)))
endpoint("/bookings", "get", array(ref("Booking")), role="PASSENGER")
endpoint("/bookings", "post", ref("Booking"), "BookingRequest", role="PASSENGER")
endpoint("/bookings/disruptions", "get", array(ref("Disruption")), role="PASSENGER")
endpoint("/bookings/{id}/alternatives", "get", array(ref("JourneyOption")), role="PASSENGER")
endpoint("/replacement-drafts", "get", array(ref("Draft")), role="PASSENGER")
endpoint("/bookings/{id}/replacement-drafts", "post", ref("Draft"), "DraftRequest", role="PASSENGER")
endpoint("/replacement-drafts/{id}/legs/{position}/confirm", "post", ref("Draft"), "ConfirmLegRequest", role="PASSENGER")
endpoint("/replacement-drafts/{id}/remaining", "get", ref("Remaining"), role="PASSENGER")
endpoint("/replacement-drafts/{id}/replan", "post", ref("Draft"), "DraftRequest", role="PASSENGER")
endpoint("/replacement-drafts/{id}/close", "post", ref("Draft"), role="PASSENGER")
endpoint("/bookings/{id}", "delete", role="PASSENGER")
endpoint("/bookings/{id}/ticket", "post", ref("Ticket"), role="PASSENGER")
endpoint("/board", "post", body="BoardRequest", role="INSPECTOR")
endpoint("/notices", "get", array(ref("Notice")))
endpoint("/notices", "post", body="NoticeRequest", role="DISPATCHER")
endpoint("/grants", "get", array(ref("Grant")), role="PASSENGER")
endpoint("/grants", "post", body="GrantRequest", role="PASSENGER")
endpoint("/grants/{observerId}", "delete", role="PASSENGER")
endpoint("/observations", "get", array(ref("Observation")), role="OBSERVER")
endpoint("/assignments", "post", body="AssignmentRequest", role="DISPATCHER")
endpoint("/assistant", "post", ref("Answer"), "Question")
endpoint("/incidents", "get", array(ref("Incident")))
endpoint("/incidents", "post", ref("Incident"), "IncidentRequest", role="PASSENGER")
endpoint("/incidents/{id}/acknowledge", "post", role="DISPATCHER")
endpoint("/insights/disruption-preview", "post", ref("DisruptionPreview"), "PreviewRequest", role="DISPATCHER")
endpoint("/insights/capacity", "get", array(ref("CapacitySignal")), role="DISPATCHER")
for path, name in [("/routes", "Route"), ("/vehicles", "Vehicle"), ("/calendars", "Calendar"), ("/templates", "Template")]:
    endpoint(path, "get", array(ref(name)), role="DISPATCHER")
    endpoint(path, "post", ref(name), name + "Request", role="DISPATCHER")
endpoint("/calendars/{id}/exceptions", "post", body="ExceptionRequest", role="DISPATCHER")
endpoint("/templates/{id}/publish", "post", obj(published=integer), "PublishRequest", role="DISPATCHER")
endpoint("/footpaths", "post", body="FootpathRequest", role="DISPATCHER")
spec = {"openapi": "3.1.0", "info": {"title": "Campus Shuttle API", "version": json.loads((root / "project-versions.json").read_text())["development"]},
        "security": [{"bearerAuth": []}], "paths": paths,
        "components": {"securitySchemes": {"bearerAuth": {"type": "http", "scheme": "bearer"}},
                       "schemas": schemas}}
out = root / "server/src/main/resources/static/openapi.json"
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(spec, indent=2, ensure_ascii=False) + "\n")
