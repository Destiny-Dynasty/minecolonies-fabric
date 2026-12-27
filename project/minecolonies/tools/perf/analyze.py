"""Summarize one or more measure-server.csv / measure-client.csv files from TickRecorder."""
import argparse
import csv
import json
import math
import statistics
from pathlib import Path


def summarize(path):
    with Path(path).open(encoding="utf-8-sig", newline="") as source:
        rows = [{key: int(value) for key, value in row.items()} for row in csv.DictReader(source)]
    if len(rows) < 2:
        raise ValueError(f"No complete window in {path}")
    intervals = [b["startNs"] - a["startNs"] for a, b in zip(rows, rows[1:])]
    if min(intervals) <= 0:
        raise ValueError(f"Out-of-order samples in {path}")
    elapsed = sorted(r["elapsedNs"] / 1e6 for r in rows)

    def q(values, fraction):
        return round(values[math.floor(fraction * (len(values) - 1))], 4)

    def total(key):
        return sum(r.get(key, 0) for r in rows)

    # Calculate the budget crossing before rounding. Keep the dispatch time
    # within those same calls so a long tick is not attributed to the bus by default.
    slow = [r for r in rows if r["elapsedNs"] > 50_000_000]
    count = len(rows)
    frequency = 1e9 / statistics.mean(intervals)
    result = {
        "samples": count,
        "rate": round(frequency, 3),
        "ms50": q(elapsed, .50),
        "ms95": q(elapsed, .95),
        "ms99": q(elapsed, .99),
        "msMean": round(statistics.mean(elapsed), 4),
        "msMax": round(elapsed[-1], 4),
        "over50": len(slow),
        "over50Ms": round(sum(r["elapsedNs"] for r in slow) / 1e6, 4),
        "over50BusMs": round(sum(r.get("dispatchNs", 0) for r in slow) / 1e6, 4),
        "interval99": q(sorted(t / 1e6 for t in intervals), .99),
        "cpuMs": round(total("cpuNs") / count / 1e6, 4),
        "threadBytes": round(total("bytes") / count, 2),
        "posts": round(total("posts") / count, 4),
        "busUs": round(total("dispatchNs") / count / 1e3, 3),
        "busBytes": round(total("dispatchBytes") / count, 2),
        "bytesPerEvent": round(total("dispatchBytes") / total("posts"), 3) if total("posts") else None,
        "busMiBSecond": round(total("dispatchBytes") / count * frequency / 2**20, 5),
    }
    for key in ("paths", "encodes", "sends", "encodedB", "sentB", "plans", "invalidations", "misses"):
        if key in rows[0]:
            result[key] = total(key)
    if "maxPlans" in rows[0]:
        result["maxPlansOnBuild"] = max(r["maxPlans"] for r in rows)
    if "gcCount" in rows[0]:
        # These are per-window counters, repeated in the CSV so a row can be inspected independently.
        for key in ("gcCount", "gcMs", "workers", "workerCpuNs", "workerBytes"):
            if not all(row[key] == rows[0][key] for row in rows):
                raise ValueError(f"Mixed measurement windows in {path}")
            result[key] = rows[0][key]
        result["workerCpuMsPerTick"] = round(result["workerCpuNs"] / count / 1e6, 4)
        result["workerBytesPerTick"] = round(result["workerBytes"] / count, 2)
    if "windowCpuNs" in rows[0]:
        span = rows[-1]["startNs"] + rows[-1]["elapsedNs"] - rows[0]["startNs"]
        for field in ("windowCpuNs", "processCpuNs"):
            if not all(row[field] == rows[0][field] for row in rows):
                raise ValueError(f"Mixed CPU windows in {path}")
        result["threadMsIncludingGaps"] = round(rows[0]["windowCpuNs"] / count / 1e6, 4)
        result["processCores"] = round(rows[0]["processCpuNs"] / span, 4)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", type=Path, nargs="+")
    parser.add_argument("--csv", action="store_true")
    args = parser.parse_args()
    data = [dict(file=f.name, **summarize(f)) for f in args.files]
    if args.csv:
        import sys
        fields = dict.fromkeys(key for row in data for key in row)
        writer = csv.DictWriter(sys.stdout, fieldnames=list(fields), lineterminator="\n")
        writer.writeheader()
        writer.writerows(data)
    else:
        print(json.dumps(data, indent=2))


if __name__ == "__main__":
    main()
