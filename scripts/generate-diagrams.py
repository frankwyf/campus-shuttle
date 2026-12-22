#!/usr/bin/env python3
"""Generate the original, synthetic diagrams used in the product documentation."""
from html import escape
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "docs" / "images"
INK = "#17343e"
MUTED = "#49636a"
TEAL = "#087c76"
MINT = "#70dfc6"
LINE = "#c8dcd7"
PAPER = "#f3f7f5"
WHITE = "#ffffff"


def rect(x, y, w, h, fill, stroke="none", radius=12):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{radius}" fill="{fill}" stroke="{stroke}"/>'


def label(x, y, value, size=16, color=INK, weight=500, anchor="start"):
    return (f'<text x="{x}" y="{y}" font-size="{size}" fill="{color}" '
            f'font-weight="{weight}" text-anchor="{anchor}">{escape(value)}</text>')


def path(d, color=TEAL, width=2, arrow=False, dash=""):
    return (f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{width}" '
            f'stroke-linecap="round" stroke-linejoin="round"'
            + (' marker-end="url(#arrow)"' if arrow else '')
            + (f' stroke-dasharray="{dash}"' if dash else '') + '/>')


def circle(x, y, r, fill, stroke="none", width=1):
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{fill}" stroke="{stroke}" stroke-width="{width}"/>'


def box(x, y, w, h, title, lines=(), fill=WHITE, stroke=LINE):
    s = rect(x, y, w, h, fill, stroke)
    s += label(x + 16, y + 28, title, 17, INK, 700)
    for i, line in enumerate(lines):
        s += label(x + 16, y + 51 + 19 * i, line, 14, MUTED)
    return s


def save(name, w, h, title, description, content, background=PAPER):
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" '
           f'role="img" aria-labelledby="title desc" font-family="system-ui, -apple-system, Segoe UI, sans-serif">'
           f'<title id="title">{escape(title)}</title><desc id="desc">{escape(description)}</desc>'
           f'<defs><marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" '
           f'markerHeight="7" orient="auto-start-reverse"><path d="M 0 0 L 10 5 L 0 10 z" fill="{TEAL}"/>'
           f'</marker></defs>{rect(0, 0, w, h, background, radius=18)}{content}</svg>\n')
    (OUT / name).write_text(svg, encoding="utf-8")


def hero():
    s = ""
    # Original route schematic, deliberately independent of real geography.
    for x in range(620, 1200, 36):
        s += path(f"M{x} 0 V360", "#254953", 1)
    for y in range(0, 361, 36):
        s += path(f"M600 {y} H1200", "#254953", 1)
    s += path("M630 282 H735 Q755 282 755 262 V172 Q755 152 775 152 H915 Q935 152 935 132 V76 Q935 56 955 56 H1128", MINT, 8)
    s += path("M756 232 H838 Q856 232 856 214 V195 Q856 177 874 177 H1078 Q1098 177 1098 197 V284", "#3a9894", 6)
    for x, y in ((660,282),(755,232),(842,152),(935,102),(1050,56),(1098,260)):
        s += circle(x, y, 10, "#16343e", MINT, 4)
    s += rect(958, 163, 102, 38, MINT, radius=10)
    s += rect(967, 170, 56, 13, "#16343e", radius=3)
    s += rect(1029, 170, 20, 13, "#16343e", radius=3)
    s += circle(978, 201, 6, "#16343e", MINT, 2) + circle(1040, 201, 6, "#16343e", MINT, 2)
    s += rect(48, 45, 45, 45, MINT, radius=13)
    s += path("M76 57 H66 Q59 57 59 63 Q59 68 66 69 L73 70 Q80 71 80 77 Q80 83 72 83 H60", "#16343e", 4)
    s += label(48, 148, "Campus Shuttle", 48, WHITE, 750)
    s += label(50, 191, "A self-hosted campus transit workspace", 22, "#c5dfd9", 500)
    s += label(50, 244, "Plan journeys  ·  Reserve seats  ·  Run service", 17, MINT, 600)
    save("hero.svg", 1200, 330, "Campus Shuttle", "An original schematic of a shuttle route and stations.", s, "#16343e")


def architecture():
    s = label(32, 42, "System architecture", 25, INK, 750)
    s += label(32, 68, "Clients connect to one API. The model boundary is optional.", 15, MUTED)
    s += box(32, 110, 204, 85, "Vue workspace", ("Web · browser",))
    s += box(32, 220, 204, 85, "Flutter client", ("Android · iOS",))
    s += rect(318, 96, 344, 266, "#e4f1ed", LINE)
    s += label(338, 125, "Spring Boot API", 20, INK, 750)
    s += label(338, 150, "Bearer authentication · authorization", 14, MUTED)
    s += box(338, 168, 144, 72, "Transit", ("Bookings",))
    s += box(498, 168, 144, 72, "Planning", ("Timetables",))
    s += box(338, 254, 144, 72, "Assistant", ("Read-only",))
    s += box(498, 254, 144, 72, "Operations", ("Incidents",))
    s += path("M236 152 H280 V177 H318", arrow=True)
    s += path("M236 262 H280 V232 H318", arrow=True)
    s += box(748, 110, 218, 90, "MySQL", ("Flyway migrations", "Relational records"))
    s += path("M662 151 H748", arrow=True)
    s += box(748, 255, 218, 90, "Model provider", ("Opt-in public facts", "No write access"), "#fff8e8", "#e3ce9d")
    s += path("M662 284 H710 V300 H748", arrow=True, dash="5 5")
    s += label(32, 402, "Trust boundaries", 15, TEAL, 700)
    s += label(32, 426, "Client requests are checked by the API. Database and provider access stay server-side.", 15, MUTED)
    save("architecture.svg", 1000, 455, "System architecture", "Web and mobile clients call the secured API, which uses MySQL and an optional model provider.", s)


def booking():
    s = label(32, 42, "Reservation and boarding", 25, INK, 750)
    s += label(32, 68, "Each state change is authorized and recorded by the API.", 15, MUTED)
    for x, title, lines in ((32, "Reserve", ("Passenger", "Trip + seat + request key")),
                             (277, "Confirmed", ("Unique seat claim", "Short-lived ticket")),
                             (522, "Boarded", ("Assigned inspector", "Ticket consumed")),
                             (767, "Cancelled", ("Passenger owns booking", "Seat claim released"))):
        s += box(x, 134, 201, 92, title, lines)
    s += path("M233 180 H277", arrow=True)
    s += path("M478 165 H522", arrow=True)
    s += path("M378 226 V269 H868 V226", arrow=True)
    s += label(627, 261, "Cancel before boarding", 14, TEAL, 650, "middle")
    s += label(32, 315, "Retries reuse the request key. A cancelled seat can be reserved again.", 15, MUTED)
    save("booking.svg", 1000, 345, "Reservation lifecycle", "A reservation becomes confirmed and can be boarded or cancelled.", s)


def routing():
    s = label(32, 42, "Earliest-arrival planning", 25, INK, 750)
    s += label(32, 68, "Illustrative timetable · times are synthetic", 15, MUTED)
    for x, name in ((120,"North Gate"),(500,"Library"),(880,"South Hall")):
        s += circle(x, 187, 18, WHITE, TEAL, 4)
        s += label(x, 226, name, 17, INK, 700, "middle")
    s += path("M140 187 H479", TEAL, 6, True)
    s += path("M520 187 H859", TEAL, 6, True)
    s += label(310, 160, "09:10 → 09:20", 16, TEAL, 700, "middle")
    s += label(690, 160, "09:25 → 09:35", 16, TEAL, 700, "middle")
    s += path("M120 169 V115 Q120 102 134 102 H866 Q880 102 880 115 V168", "#779399", 2, True, "5 5")
    s += label(500, 94, "Direct service arrives 09:45", 14, MUTED, 600, "middle")
    s += rect(32, 263, 936, 54, "#e0f1eb", LINE)
    s += label(48, 296, "Result · 09:35 arrival with one transfer; the two-minute transfer buffer is satisfied.", 16, INK, 600)
    save("routing.svg", 1000, 345, "Earliest-arrival example", "A transfer via Library arrives at 09:35, earlier than the direct service at 09:45.", s)


def assistant():
    s = label(32, 42, "Read-only assistant", 25, INK, 750)
    s += label(32, 68, "Local timetable facts remain available when the model is disabled or unavailable.", 15, MUTED)
    s += box(32, 119, 200, 92, "Question", ("Recognize stops", "or service intent"))
    s += box(280, 119, 200, 92, "Local planner", ("Query timetable", "Build source facts"))
    s += box(528, 119, 200, 92, "Optional model", ("Explicit opt-in", "IDs and style only"), "#fff8e8", "#e3ce9d")
    s += box(776, 119, 192, 92, "Answer", ("Verified references", "Local rendering"))
    for a,b in ((232,280),(480,528),(728,776)):
        s += path(f"M{a} 165 H{b}", arrow=True, dash="5 4" if a == 480 else "")
    s += path("M380 211 V262 H872 V211", arrow=True)
    s += label(625, 252, "Deterministic fallback", 14, TEAL, 650, "middle")
    s += label(32, 316, "The model receives no account, booking or original question data and cannot change service.", 15, MUTED)
    save("assistant.svg", 1000, 345, "Read-only assistant flow", "Local planning provides facts to an optional model and always supports a deterministic fallback.", s)


def publication():
    s = label(32, 42, "Service publication and cancellation", 25, INK, 750)
    s += label(32, 68, "Manual templates and CSV imports share the publication lock and slot rules.", 15, MUTED)
    for x, title, lines in (
        (32, "Prepare", ("Route, vehicle, calendar", "Local departure")),
        (272, "Validate", ("Service date and zone", "Check duplicate slot")),
        (512, "Publish", ("Create trip", "Retain stable trip ID")),
        (752, "Cancel", ("Record reason", "Revoke confirmed tickets"))):
        s += box(x, 119, 216, 100, title, lines)
    for x in (248, 488, 728):
        s += path(f"M{x} 169 h24", arrow=True)
    s += rect(32, 260, 936, 54, "#e0f1eb", LINE)
    s += label(48, 292, "Boarded records remain available for audit. Cancelled trips leave planning results.", 16, INK, 600)
    save("publication.svg", 1000, 345, "Service lifecycle", "Shared validation precedes publication and audited cancellation.", s)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for generate in (hero, architecture, booking, routing, assistant, publication):
        generate()
