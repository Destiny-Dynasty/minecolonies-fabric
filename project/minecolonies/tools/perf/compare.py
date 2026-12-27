"""Check matched recording windows and summarize their paired changes."""
import argparse
import csv
import json
from pathlib import Path
from statistics import median

from analyze import summarize


def events(path, summary):
    counts = {}
    with path.with_name(path.stem + "-events.csv").open(encoding="utf-8-sig", newline="") as stream:
        for row in csv.DictReader(stream):
            event = row["event"]
            if event in counts:
                raise ValueError(f"Duplicate event in {path}: {event}")
            counts[event] = int(row["posts"])
    if sum(counts.values()) != round(summary["posts"] * summary["samples"]):
        raise ValueError(f"Post counts do not match in {path}")
    return counts


def compare(before, after, client=False, allow_single_sound=False):
    left = summarize(before)
    right = summarize(after)
    if left["samples"] != right["samples"]:
        raise ValueError(f"Unequal sample counts in {before} and {after}")
    a, b = events(before, left), events(after, right)
    sound = "com.minecolonies.fabric.client.event.sound.PlaySoundEvent"
    variation = {}
    for event in sorted(a.keys() | b.keys()):
        if client and allow_single_sound and event == sound and max(a.get(sound, 0), b.get(sound, 0)) <= 1:
            # Keep all bytes and raw counts in the sample. Account for an incidental
            # sound without relaxing any render, client tick or server check.
            if a.get(sound, 0) != b.get(sound, 0):
                variation[sound] = [a.get(sound, 0), b.get(sound, 0)]
            continue
        if event not in a or event not in b:
            raise ValueError(f"Event types changed: {a.keys() ^ b.keys()}")
        # A client tick is time based, while each recording samples a fixed
        # number of frames. Check its rate in Hz, not its absolute count.
        if client and event.endswith("$ClientTickEvent"):
            hz = [x[event] * summary["rate"] / summary["samples"] for x, summary in ((a, left), (b, right))]
            if abs(hz[0] - hz[1]) > 1.0:
                raise ValueError(f"Client tick rate changed: {hz}")
        elif a[event] != b[event]:
            raise ValueError(f"Count for {event} changed from {a[event]} to {b[event]}")
    delta = {}
    for key in ("rate", "ms50", "ms95", "ms99", "interval99", "threadBytes", "bytesPerEvent",
                "busBytes", "busUs", "threadMsIncludingGaps", "processCores", "workerBytesPerTick"):
        if left.get(key) and key in right and right[key] is not None:
            delta[key] = round((right[key] / left[key] - 1) * 100, 4)
    return dict(before=dict(file=before.name, events=a, **left), after=dict(file=after.name, events=b, **right),
                changePercent=delta, incidentalCounts=variation)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pair", type=Path, nargs=2, required=True, action="append", metavar=("BASE", "CANDIDATE"))
    parser.add_argument("--client", action="store_true", help="Allow up to 1 Hz variation in time-based client ticks")
    parser.add_argument("--allow-single-sound", action="store_true",
                        help="Report, but allow, a single extra client PlaySoundEvent in a pair")
    args = parser.parse_args()
    if args.allow_single_sound and not args.client:
        parser.error("--allow-single-sound needs --client")
    pairs = [compare(a, b, args.client, args.allow_single_sound) for a, b in args.pair]
    changes = [pair["changePercent"] for pair in pairs]
    summary = {name: median(pair[name] for pair in changes) for name in sorted(set.intersection(*map(set, changes)))}
    print(json.dumps(dict(medianChangePercent=summary, pairs=pairs), indent=2))


if __name__ == "__main__":
    main()
