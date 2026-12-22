"""Separate successful planning latency from capacity and transport failures."""
import math


def summarize(results, elapsed):
    statuses = {}
    for _, status in results:
        statuses[str(status)] = statuses.get(str(status), 0) + 1
    successes = sorted(latency for latency, status in results if 200 <= status < 300)

    def percentile(values, fraction):
        return round(values[max(0, math.ceil(fraction * len(values)) - 1)], 3) if values else None

    return {
        "statuses": statuses,
        "successCount": len(successes),
        "limited429": statuses.get("429", 0),
        "connectionFailures": statuses.get("0", 0),
        "otherErrors": sum(count for code, count in statuses.items()
                           if code != "0" and code != "429" and not 200 <= int(code) < 300),
        "successP50Ms": percentile(successes, .5),
        "successP95Ms": percentile(successes, .95),
        "successP99Ms": percentile(successes, .99),
        "successRequestsPerSecond": round(len(successes) / elapsed, 2),
        "allRequestsPerSecond": round(len(results) / elapsed, 2),
    }
