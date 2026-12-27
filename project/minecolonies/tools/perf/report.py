"""Create a self-contained comparison from the paired measurements committed with a release."""
import argparse
import csv
import json
from pathlib import Path
from collections import defaultdict

DEFAULT = Path(__file__).resolve().parents[4] / "docs/performance/1.0.23"
SCENARIOS = {
    "poblacion": "Población en servidor dedicado",
    "verificacion": "JAR final en dedicado · 100 ciudadanos",
    "clientes-colonia": "Colonia en Destiny",
    "nombres": "Nombres de los ciudadanos · 1.0.23",
    "viajes": "Viajes completos",
    "oficios": "Construcción y reparto",
    "incursion": "Combate",
    "poblacion-debug": "Población con registro de IA",
    "bus-servidor": "Bus en dedicado · 1.0.22",
    "bus-destiny": "Bus en Destiny · 1.0.22",
    "bus-servidor-1.0.1": "Bus en dedicado · 1.0.1",
    "bus-destiny-1.0.1": "Bus en Destiny · 1.0.1",
}
NUMBERS = ("samples rate ms50 ms95 ms99 msMean msMax over50 over50Ms over50BusMs interval99 cpuMs threadBytes posts busUs busBytes bytesPerEvent "
           "paths encodes sends encodedB sentB gcCount gcMs workerBytesPerTick processCores pcCpuMean "
           "workerCpuMsPerTick threadMsIncludingGaps pcFreeMinGiB pcCpuMax alive issued reached meters "
           "tracked active roster goals permanent interactions delivery50 deliveryMax workTicks "
           "arrived timeouts travel50 travel95 travel99 travelMax clearedBy firstStrike enemies blocks deliveries "
           "blocksPerMinute deliveriesPerMinute progressTicks guards strikes counterHits").split()


def paired_rows(file):
    groups = defaultdict(dict)
    with file.open(encoding="utf-8-sig", newline="") as data:
        for row in csv.DictReader(data):
            if row["pair"] == "-" or row.get("accepted") == "0":
                continue
            group = groups[(row["side"], row["scene"], int(row["pair"]))]
            if row.get("alwaysRenderNameTag"):
                arm = {"on": "a", "off": "b"}[row["alwaysRenderNameTag"]]
            else:
                arm = {"original": "a", "base": "a", "23": "b", "strict": "b", "legacy": "b"}[row["jar"]]
            if arm in group:
                raise ValueError((file, row["run"], row["scene"], "duplicate"))
            group[arm] = row
    for (side, scene, pair), group in groups.items():
        key = (file, side, scene, pair)
        if set(group) != {"a", "b"}:
            raise ValueError((*key, "missing arm"))
        a, b = group["a"], group["b"]
        if float(a["samples"]) <= 0:
            raise ValueError((*key, "empty window"))
        required = ["samples", "JFR", "diagnostics", "camera", "heap"]
        if a.get("alwaysRenderNameTag") or b.get("alwaysRenderNameTag"):
            if a.get("alwaysRenderNameTag") != "on" or b.get("alwaysRenderNameTag") != "off":
                raise ValueError((*key, "inconsistent comparison"))
            required.extend(["jar", "jarSHA256", "probeSHA256"])
        for column in required:
            if a.get(column) != b.get(column):
                raise ValueError((*key, column))
        yield side, scene, pair, a, b


def metric(row, key):
    def field(name):
        # Early runs predate some counters. A blank CSV cell must not become zero.
        value = row[name]
        if value is None or value == "":
            raise KeyError(name)
        return float(value)

    if key == "mib":
        return field("threadBytes") * field("rate") / 1048576
    if key == "pathRate":
        return field("paths") * field("rate") / field("samples")
    if key == "speed":
        return field("meters") * 20 / field("progressTicks")
    return field(key)


def pairs(file, release_hash=None, measured_hash=None):
    def values(row):
        values = {"run": row["run"], "hash": row.get("jarSHA256", "")[:12],
                  **{k: float(row[k]) for k in NUMBERS if row.get(k)}}
        for key in ("mib", "pathRate", "speed"):
            try:
                values[key] = metric(values, key)
            except (KeyError, ZeroDivisionError):
                continue
        return values

    for side, scene, pair, a, b in paired_rows(file):
        yield {"side": side, "scene": scene, "pair": pair, "jfr": a.get("JFR") == "1",
               "release": bool(release_hash and b.get("jarSHA256") == release_hash),
               "measured": bool(measured_hash and b.get("jarSHA256") == measured_hash),
               "a": values(a), "b": values(b)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", nargs="?", type=Path, default=DEFAULT)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    manifest = args.folder / "distribucion.json"
    release = json.loads(manifest.read_text(encoding="utf-8-sig"))["minecolonies"]["sha256"] if manifest.is_file() else None
    changes = args.folder / "cambio-planos.json"
    measured = json.loads(changes.read_text(encoding="utf-8-sig"))["beforeSHA256"] if changes.is_file() else None
    data = {key: {"label": label, "rows": list(pairs(args.folder / (key + ".csv"), release, measured))}
            for key, label in SCENARIOS.items()}
    payload = json.dumps(data, ensure_ascii=False, separators=(",", ":"), allow_nan=False).replace("<", r"\u003c")
    template = Path(__file__).with_name("report.template.html").read_text(encoding="utf-8")
    target = args.output or args.folder / "informe.html"
    target.write_text(template.replace("/*PAIRED_DATA*/", payload), encoding="utf-8")
    print(target, sum(len(group["rows"]) for group in data.values()), "pairs")


if __name__ == "__main__":
    main()
