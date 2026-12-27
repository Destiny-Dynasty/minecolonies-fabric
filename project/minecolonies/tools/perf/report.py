"""Create a self-contained comparison from the paired measurements committed with a release."""
import argparse
import csv
import json
from pathlib import Path
from collections import defaultdict

DEFAULT = Path(__file__).resolve().parents[4] / "docs/performance/1.0.23"
SCENARIOS = {
    "poblacion": "Población en servidor dedicado",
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
NUMBERS = ("samples rate ms50 ms95 ms99 interval99 cpuMs threadBytes posts busUs busBytes bytesPerEvent "
           "paths encodes sends encodedB sentB gcCount gcMs workerBytesPerTick processCores pcCpuMean "
           "workerCpuMsPerTick threadMsIncludingGaps pcFreeMinGiB pcCpuMax alive issued reached meters "
           "tracked active roster goals permanent interactions delivery50 deliveryMax workTicks "
           "arrived timeouts travel50 travel95 travel99 clearedBy enemies blocks deliveries").split()


def pairs(file):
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
            group[arm] = {"run": row["run"], "hash": row.get("jarSHA256", "")[:12],
                          **{k: float(row[k]) for k in NUMBERS if row.get(k)}}
    for (side, scene, pair), group in groups.items():
        if set(group) != {"a", "b"} or group["a"]["samples"] != group["b"]["samples"]:
            raise ValueError((file, side, scene, pair))
        yield {"side": side, "scene": scene, "pair": pair, **group}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", nargs="?", type=Path, default=DEFAULT)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    data = {key: {"label": label, "rows": list(pairs(args.folder / (key + ".csv")))}
            for key, label in SCENARIOS.items()}
    payload = json.dumps(data, ensure_ascii=False, separators=(",", ":"), allow_nan=False).replace("<", r"\u003c")
    template = Path(__file__).with_name("report.template.html").read_text(encoding="utf-8")
    target = args.output or args.folder / "informe.html"
    target.write_text(template.replace("/*PAIRED_DATA*/", payload), encoding="utf-8")
    print(target, sum(len(group["rows"]) for group in data.values()), "pairs")


if __name__ == "__main__":
    main()
