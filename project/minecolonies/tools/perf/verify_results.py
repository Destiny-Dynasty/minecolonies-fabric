"""Validate the published 1.0.23 comparisons and their gameplay controls without starting Minecraft."""

import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import json
from math import isfinite
from pathlib import Path
from statistics import median
from zipfile import ZipFile

from report import DEFAULT, SCENARIOS, paired_rows


def require(condition, message):
    if not condition:
        raise ValueError(message)


def records(folder, name):
    with (folder / (name + ".csv")).open(encoding="utf-8-sig", newline="") as stream:
        rows = list(csv.DictReader(stream))
    require(bool(rows), f"{name}: empty table")
    return rows


def verify_artifact(stream, expected):
    digest = hashlib.sha256()
    size = 0
    for block in iter(lambda: stream.read(256 * 1024), b""):
        digest.update(block)
        size += len(block)
    require(size == expected["size"], (expected["file"], "size"))
    require(digest.hexdigest() == expected["sha256"], (expected["file"], "SHA-256"))


MODS = ("minecolonies", "blockui", "structurize", "multipiston", "domum_ornamentum", "fabric-api")
# Other Fabric API builds can be compatible. Only these two were verified for this release.
PACK_API = {"version": "0.92.12+1.20.1", "file": "fabric-api-0.92.12+1.20.1.jar", "size": 2137232,
            "sha256": "4197ff4fbdac13cffccd267c1bc59e9fbabb2b5683a9d5f8023f4b5ea16a1c1e"}


def check_mods(folder, manifest):
    """Read top-level Fabric IDs, then verify the tested files independently of their names."""
    found = defaultdict(list)
    for jar in sorted(folder.iterdir()):
        if jar.name.startswith(".") or jar.suffix.lower() != ".jar" or not jar.is_file():
            continue
        with ZipFile(jar) as archive:
            if "fabric.mod.json" not in archive.namelist():
                continue
            info = archive.getinfo("fabric.mod.json")
            require(info.file_size <= 1024 * 1024, (jar.name, "oversized metadata"))
            # Some pack metadata includes literal line breaks inside descriptions.
            data = json.loads(archive.read(info).decode("utf-8-sig"), strict=False)
            found[data["id"]].append((jar, data["version"]))
    versions = {}
    for mod in MODS:
        copies = found[mod]
        require(len(copies) == 1, (mod, "expected one JAR", [f.name for f, _ in copies]))
        file, version = copies[0]
        expected = PACK_API if mod == "fabric-api" and version == PACK_API["version"] else manifest[mod]
        require(version == expected["version"], (mod, version, "not the tested version"))
        with file.open("rb") as stream:
            verify_artifact(stream, expected)
        versions[mod] = version
    duplicates = {mod: [f.name for f, _ in entries] for mod, entries in found.items() if len(entries) > 1}
    return versions, duplicates


def check_bundle(path, manifest):
    """Verify the exact archive and each nested JAR without installing or extracting anything."""
    targets = {"mods/" + manifest[m]["file"]: manifest[m] for m in MODS}
    require(len(targets) == len(MODS), "repeated file in manifest")
    with path.open("rb") as stream:
        verify_artifact(stream, manifest["zip"])
        with ZipFile(stream) as archive:
            entries = [s for s in archive.namelist() if s.startswith("mods/") and not s.endswith("/")]
            require(sorted(entries) == sorted(targets), "unexpected files in mods/")
            for name in entries:
                with archive.open(name) as member:
                    verify_artifact(member, targets[name])


def check_dispatch(before, after):
    """Check each accepted event control, including the full cost of incidental sounds."""
    label = (before["run"], after["run"], before["side"], before["scene"])
    for key in ("bytesPerEvent", "busBytes"):
        original = float(before[key])
        require(isfinite(original) and original > 0 and 0 <= float(after[key]) <= original * .05, (label, key))
    for key in before:
        if not (key[0].isupper() and key.endswith("Event")):
            continue
        a, b = (int(r.get(key) or 0) for r in (before, after))
        if key == "ClientTickEvent":
            hz = [count * float(r["rate"]) / int(r["samples"]) for count, r in ((a, before), (b, after))]
            require(abs(hz[0] - hz[1]) <= 1.0, (label, key, hz))
        elif key == "PlaySoundEvent" and before["side"] == "client" and max(a, b) <= 1:
            continue
        else:
            require(a == b, (label, key, a, b))


def check_progress(dataset, row):
    label = (row["run"], row["side"], row["scene"])
    n = int(row["samples"])
    if row["side"] == "server":
        require(int(row["ServerTickEvent"]) == 2 * n, (label, "server phases"))
        levels = 9 if dataset.startswith("bus-destiny") or dataset in ("clientes-colonia", "nombres", "arranques") else 3
        require(int(row["LevelTickEvent"]) == 2 * levels * n, (label, "level phases"))
    else:
        require(int(row["RenderLevelStageEvent"]) == 2 * n, (label, "render phases"))

    expected = {}
    if dataset == "viajes":
        expected.update(alive=100, issued=300, arrived=300, timeouts=0)
    elif dataset == "oficios":
        expected.update(projects=4, blocks=68, deliveries=8)
    elif dataset == "incursion":
        expected.update(guards=8, enemies=0, engaged=24)
    elif dataset in ("clientes-colonia", "nombres", "poblacion", "poblacion-debug", "verificacion"):
        population = int(row["scene"][:-1])
        if row["side"] == "server":
            expected.update(alive=population, watchers=1)
        if dataset in ("clientes-colonia", "nombres"):
            expected.update(tracked=population, roster=population, active=population)
            if row["jar"] == "23":
                expected["goals"] = 0
            if dataset == "nombres":
                expected["permanent"] = population if row["alwaysRenderNameTag"] == "on" else 0
    for key, value in expected.items():
        require(int(row[key]) == value, (label, key, row[key], value))


# Per-side window lengths and complete pairs accepted by this release's protocol.
POPULATION = "0i 10i 10w 50i 50w 100i 100w"
PACK = "empty town crowd away extra"
COVERAGE = {
    "poblacion": (POPULATION, 3, 400, 0),
    "poblacion-debug": (POPULATION, 2, 400, 0),
    "verificacion": ("100i 100w", 1, 400, 0),
    "clientes-colonia": ("0i 10w 50w 100i 100w", 4, 400, 660),
    "nombres": ("100i 100w", 3, 400, 660),
    "viajes": ("100t", 3, 1140, 0),
    "oficios": ("jobs", 3, 1100, 0),
    "incursion": ("raid", 3, 550, 0),
    "bus-servidor": ("empty pop", 3, 600, 0),
    "bus-servidor-1.0.1": ("empty", 3, 600, 0),
    "bus-destiny": (PACK, 3, 264, 480),
    "bus-destiny-1.0.1": (PACK, 4, 264, 480),
}


def check_coverage(dataset, windows):
    scenes, runs, ticks, frames = COVERAGE[dataset]
    expected = {(side, scene, pair): size for side, size in (("server", ticks), ("client", frames)) if size
                for scene in scenes.split() for pair in range(1, runs + 1)}
    if dataset == "bus-destiny-1.0.1":
        # Two crowd captures lacked a matched client event workload. Their server ticks were valid.
        for pair in (1, 2):
            del expected["client", "crowd", pair]
    require(windows.keys() == expected.keys(), (dataset, "unexpected or missing windows", windows.keys() ^ expected.keys()))
    for key, size in expected.items():
        require(windows[key] == size, (dataset, key, "samples", windows[key], size))


def check_pairs(folder, release, measured):
    total = 0
    digests = {}
    for dataset in SCENARIOS:
        scenes = defaultdict(set)
        windows = {}
        for side, scene, pair, a, b in paired_rows(folder / (dataset + ".csv")):
            windows[side, scene, pair] = int(a["samples"])
            for row in (a, b):
                for field in ("rate", "ms50", "ms95", "ms99", "interval99", "threadBytes"):
                    value = float(row[field])
                    require(isfinite(value) and value > 0, (row["run"], scene, field, value))
                require(float(row["ms50"]) <= float(row["ms95"]) <= float(row["ms99"]) <= float(row["msMax"]),
                        (row["run"], scene, "percentiles"))
                ident, digest = row["run"], row["jarSHA256"]
                require(len(digest) == 64 and digest == digests.setdefault(ident, digest), (ident, digest))
                check_progress(dataset, row)
                if dataset == "verificacion":
                    require(int(row["samples"]) == 400 and row["diagnostics"] == "false", (ident, "release run"))
                    require(int(row["issued"]) == (349 if scene == "100w" else 0), (ident, "movement orders"))
            if dataset == "nombres":
                require(a["tomlSHA256"] != b["tomlSHA256"] and a["jarSHA256"] == b["jarSHA256"] == release,
                        (side, scene, "name tag settings"))
            if dataset.startswith("bus-"):
                check_dispatch(a, b)
            scenes[(side, scene)].add(b["jarSHA256"])
            total += 1
        check_coverage(dataset, windows)
        if not dataset.startswith("bus-") and dataset != "poblacion-debug":
            for key, hashes in scenes.items():
                if dataset in ("nombres", "verificacion"):
                    require(hashes == {release}, (dataset, key, "expected distribution JAR"))
                else:
                    require(measured in hashes, (dataset, key, "missing measured build"))
    return total


def check_session(data, release):
    require(data["jar"] == release and data["cycles"] == 10, "wrong session or build")
    require(data["codes"] == [0, 0] and data["serverExit"] == 0, "unclean shutdown")
    for key in ("samePersonalPack", "identicalClientConfig", "inventoryCorrect", "sameBlueprint", "released"):
        require(data[key] is True, key)
    require(len(data["audit"]) == 2, "missing restart audit")
    for audit in data["audit"]:
        totals = audit["fabric"]
        require(totals == audit["port"] and not audit["errors"], audit["run"])
        require(totals["joins"] == totals["leaves"] >= 2, audit["run"])
        for phase in ("server", "world", "nether", "end"):
            require(totals[phase + "Start"] == totals[phase + "End"] == totals["serverStart"] > 0, phase)
    for field, value in dict(citizens=3, buildings=5, blocks=17, workOrders=0).items():
        require(data["after"][field] == data["restored"][field] == value, field)
    require([e["amount"] for e in data["inventory"]] == [7, 3, 0], "inventory")
    require(all(e["seen"] == [True, True] for e in data["inventory"]), "observer")
    require(len(data["views"]) == 2, "previews")
    for view in data["views"]:
        for stage in ("pixels", "turned"):
            sample = view[stage]
            require(sample["changed"] > 0 and sample["glErrors"] == 0, stage)


def check_migration(data, release, *, legacy=True):
    require(data["jarSHA256"] == release and len(data["reloads"]) == 2, "migration setup")
    require(data["initialUUIDs"] == data["initialTeamMatches"] == (0 if legacy else 100), "world identity format")
    for key in ("initialEntityCount", "uniqueInitialEntities", "initialBindings", "initialRoster"):
        require(data[key] == 100, key)
    for cycle, result in enumerate(data["reloads"], 1):
        require(result["cycle"] == cycle and result["exact"] and result["sameCitizensAndBuildings"], ("migration", cycle))
        require(result["retainedBindings"] == (0 if legacy and cycle == 1 else 100), ("retained identities", cycle))
        require(result["exit"] == result["teamWarnings"] == result["errors"] == 0, ("shutdown", cycle))
        for key in ("observed", "uniqueLive", "bound", "uniqueBindings", "matchingLive", "roster", "matchingTeam",
                    "sameBindingsAsBase", "matchingDiskBindings", "savedEntities", "matchingDisk", "sameUUIDsAsBase",
                    "matchingOriginalEntities"):
            require(result[key] == 100, ("migration", cycle, key))


def check_clients(folder, manifest):
    release = manifest["minecolonies"]["sha256"]
    profiles = {"destiny", "destiny-lite", "destiny-staff"}
    starts = records(folder, "arranques")
    require(Counter((r["profile"], r["side"]) for r in starts) ==
            Counter((p, s) for p in profiles for s in ("client", "server")), "profile coverage")
    for row in starts:
        require(row["jarSHA256"] == release, row["profile"])
        check_progress("arranques", row)
        require(row["blockuiSHA256"] == manifest["blockui"]["sha256"], (row["run"], "BlockUI"))
        ticks, frames = 264, 480
        require(int(row["samples"]) == (ticks if row["side"] == "server" else frames), (row["run"], "samples"))
        require(row["scene"] == "empty", (row["run"], "scene"))
        require(row["fabric-api"] == PACK_API["version"], (row["run"], "Fabric API"))
        for mod in ("minecolonies", "blockui", "structurize", "multipiston", "domum_ornamentum"):
            require(row[mod] == manifest[mod]["version"], (row["profile"], mod))
        require(row["create"] == "6.0.8.1+build.1744-mc1.20.1" and row["forgeconfigapiport"] == "8.0.3",
                (row["profile"], "compatibility"))
    hooks = {r["run"]: r for r in records(folder, "consulta-mundo") if r["jarSHA256"] == release}
    names = records(folder, "nombres")
    ui = json.loads((folder / "cambio-blockui.json").read_text(encoding="utf-8-sig"))
    require(ui["currentBundleSHA256"] == manifest["zip"]["sha256"] and
            ui["afterSHA256"] == manifest["blockui"]["sha256"] and ui["afterSHA256"] != ui["beforeSHA256"],
            "BlockUI release")
    require(ui["entriesBefore"] == ui["entriesAfter"] == ui["sameFiles"] + 1 and
            set(ui["changed"]) == {"com/ldtteam/blockui/controls/TextField.class"}, "BlockUI changes")
    require({r["blockuiSHA256"] for r in names} == {ui["beforeSHA256"]}, "BlockUI changed during name tag comparison")
    require(len({r["probeSHA256"] for r in starts + names}) == 1, "different client probes")
    release_runs = {r["run"] for r in starts}
    tested = release_runs | {r["run"] for r in names}
    require(tested <= hooks.keys(), "missing in-world/menu comparison")
    for run, row in hooks.items():
        for prefix, absent in (("world", "false"), ("menu", "true")):
            require(row[prefix + "Absent"] == absent and int(row[prefix + "Checks"]) == 3456, (run, prefix))
            require(int(row[prefix + "Errors"]) == 0 and float(row[prefix + "B"]) == 0, (run, prefix))
    details = [r for r in records(folder, "cliente-detalle") if r["jarSHA256"] == release]
    require(profiles <= {r["profile"] for r in details} and Counter(r["run"] for r in details) == Counter(tested),
            "incomplete client diagnostics")
    require(any(r["fixedErrors"] for r in details), "missing scroll test")
    for row in details:
        for key in ("emiErrors", "mineAtlasWarnings", "sectionRemovalWarnings", "duringMeasure"):
            require(int(row[key]) == 0, (row["run"], key))
        if row["run"] in release_runs:
            require(row["emptyClipWarnings"] == "0" and row["fixedErrors"] == "0",
                    (row["run"], "empty input or list"))
        if row["fixedErrors"]:
            for key in ("fixedErrors", "variableErrors", "xmlBindings"):
                require(int(row[key]) == 0, (row["run"], key))
        if row["modelReuse"]:
            for key in ("modelReuse", "idChanged", "sexChanged", "suffixChanged"):
                require(row[key] == "true", (row["run"], key))


def check_work(summaries, projects):
    by_run = defaultdict(list)
    for row in projects:
        by_run[row["run"]].append(row)
    require(Counter(x["run"] for x in summaries) == Counter(by_run.keys()), "missing work summary")
    for summary in summaries:
        run = summary["run"]
        projects = by_run[run]
        require(sorted(int(p["project"]) for p in projects) == [1, 2, 3, 4], (run, "projects"))
        waits = []
        last = 0
        for row in projects:
            require(row["jarSHA256"] == summary["jarSHA256"], (run, "work version"))
            start, end = int(row["requested"]), int(row["done"])
            require(int(row["blocks"]) == 17 and int(row["lastQueue"]) == 0, (run, "unfinished work"))
            for item in ("stone", "cobble"):
                arrival = int(row[item + "At"])
                require(0 < start <= arrival <= end, (run, item))
                waits.append(arrival - start)
                require(waits[-1] == int(row[item + "Ticks"]), (run, item, "duration"))
                last = max(last, arrival)
        require(int(summary["workTicks"]) == max(int(p["done"]) for p in projects), (run, "duration"))
        require(int(summary["allDelivered"]) == last, (run, "last delivery"))
        require(int(summary["deliveryMax"]) == max(waits) and float(summary["delivery50"]) == median(waits),
                (run, "delivery latency"))


def check_night(row):
    name, events, n = row["run"], row["events"], row["ticks"]
    require(row["exit"] == row["errors"] == 0 and row["sameProperties"], (name, "server"))
    require(row["fabric"] == row["port"], (name, "Fabric audit"))
    require(events["TickEvent$LevelTickEvent"] == n * 6 and events["TickEvent$ServerTickEvent"] == n * 2 and
            events["TickEvent$PlayerTickEvent"] == n == 240, (name, "ticks"))
    if row["initialSpawn"] == "field":
        require(row["spawns"] == "observed" and row["entitiesOnPlatform"]["nonPlayerOnPlatform"] > 0,
                (name, "empty field"))
        for key in ("MobSpawnEvent$PositionCheck", "EntityJoinLevelEvent"):
            require(events.get(key, 0) > 0, (name, key))
    else:
        result = row["obstacle"]
        for key in ("occupied", "uniqueSlots", "compared", "issued", "advanced", "onFloor"):
            require(result[key] == 10, (name, key))
        require(result["beforeOutcomes"]["NO_PROGRESS"] == result["afterOutcomes"]["REACHABLE"] == 10,
                (name, "gates"))


def check_motion(folder, release):
    def scenes(table, run):
        return {r["scene"]: r for r in records(folder, table) if r["run"] == run}

    reference = scenes("rutas", "route-a4")
    candidate = scenes("rutas", "route-w2")
    require(len(candidate) == 10 and reference.keys() == candidate.keys(), "route coverage")
    for key, row in candidate.items():
        require(row["jarSHA256"] == release and row["rounds"] == reference[key]["rounds"] == "120", key)
        if key in ("wander", "around", "room", "yard"):
            require(row["reached"] == row["walked"] == row["rounds"] and int(row["unique"]) > 1, key)
        else:
            for attr in ("reachable", "nodes", "visited", "fingerprint", "endX", "endY", "endZ"):
                require(row[attr] and row[attr] == reference[key][attr], (key, attr))
    before = scenes("colisiones", "steps-a3")
    after = scenes("colisiones", "steps-b3")
    require(before.keys() == after.keys() == {"walk", "edge", "wall", "rest"}, "collision coverage")
    for key, row in after.items():
        require(row["jarSHA256"] == release and row["moves"] == before[key]["moves"] == "512" and
                row["checksum"] == before[key]["checksum"], (key, "motion"))


def check_saves(saved, release):
    attempts = defaultdict(list)
    for row in saved:
        run = row["run"]
        n = int(row["citizens"])
        require(int(row["uniqueIds"]) == n > 0, (run, "duplicate or empty colony"))
        require(0 < float(row["flushMs"]) <= float(row["roundTripMs"]), (run, "save duration"))
        if row["version"] == "1.0.23":
            require(row["jarSHA256"] == release, (run, "unexpected version"))
            require(int(row["uuids"]) == int(row["uniqueUUIDs"]) == n, (run, "entity bindings"))
        attempts[run].append(int(row["attempt"]))
    for run, values in attempts.items():
        require(sorted(values) == [0, 1, 2, 3], (run, "incomplete save series"))


def check_anchors(data, release):
    require(data["jarSHA256"] == release, "placement JAR")
    stages = data["stages"]
    require([s["phase"] for s in stages] == ["prepare", "verify", "remove", "verify-removed"], "claim sequence")
    require([s["count"] for s in stages] == [1, 1, 1, 5], "unexpected colony count after restart")
    for stage in stages:
        require(stage["saved"] and stage["exit"] == 0, stage["phase"])
    require(stages[-1]["renamedAndBound"] == 1, "citizen name tag")
    expected = [["Persistence phase claims_prepare"],
                ["Persistence phase claims_verify", "Persistence phase claims_mixed_roundtrip"],
                ["Persistence phase claims_remove"],
                ["Persistence phase claims_verify_removed", "Citizen right-click dispatch",
                 "Creative placement creative_miner_pretty", "Creative placement creative_miner_complete",
                 "Creative placement creative_miner_pretty_2"]]
    require([s["assertions"] for s in stages] == expected, "missing placement or persistence test")


def check_builds(render, placement, release):
    require(render["afterSHA256"] == placement["beforeSHA256"] and placement["afterSHA256"] == release,
            "broken chain of build hashes")
    expected = {"AbstractBlockHut", "AbstractSchematicProvider", "TileEntityColonyBuilding", "BlueprintMapping",
                "MineColoniesCreativePlacementGameTests", "MineColoniesStructureGameTests"}
    for delta, names in ((render, {"RackBakedModel"}), (placement, expected)):
        changed = delta["changed"]
        require(delta["entriesBefore"] == delta["entriesAfter"] == delta["sameFiles"] + len(changed),
                "incomplete JAR comparison")
        require({Path(file).stem.split("$")[0] for file in changed} == names, "unexpected class change")
        for path, item in changed.items():
            require(path.endswith(".class") and len(item["before"]) == len(item["after"]) == 64 and
                    item["before"] != item["after"], path)
    return placement["beforeSHA256"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", nargs="?", type=Path, default=DEFAULT)
    parser.add_argument("--bundle", type=Path, help="also check an original server ZIP and its six distribution JARs")
    parser.add_argument("--mods", type=Path, help="also verify a local mods folder against the two tested Fabric API builds")
    args = parser.parse_args()
    folder = args.folder
    manifest = json.loads((folder / "distribucion.json").read_text(encoding="utf-8-sig"))
    release = manifest["minecolonies"]["sha256"]
    if args.mods:
        versions, duplicates = check_mods(args.mods, manifest)
        for mod, version in versions.items():
            print(f"Verified {mod} {version}")
        for mod, files in duplicates.items():
            print(f"Other duplicate Fabric ID {mod}: {', '.join(files)}")
    if args.bundle:
        check_bundle(args.bundle, manifest)
        print(f"Verified {args.bundle.name} and its six JARs.")
    measured = check_builds(json.loads((folder / "cambio-cliente.json").read_text(encoding="utf-8-sig")),
                            json.loads((folder / "cambio-planos.json").read_text(encoding="utf-8-sig")), release)
    check_anchors(json.loads((folder / "persistencia.json").read_text(encoding="utf-8-sig")), release)
    require(SCENARIOS.keys() == COVERAGE.keys(), "unexpected data sets")
    total = check_pairs(folder, release, measured)
    check_clients(folder, manifest)
    check_motion(folder, measured)
    nights = json.loads((folder / "apariciones.json").read_text(encoding="utf-8-sig"))
    require(Counter((r["initialSpawn"], r["jarSHA256"] == measured) for r in nights) ==
            Counter((where, new) for where in ("default", "field") for new in (False, True)), "night fixtures")
    for night in nights:
        check_night(night)
    check_work(records(folder, "oficios"), records(folder, "obras"))
    for session in ("sesion.json", "sesion-repetida.json"):
        check_session(json.loads((folder / session).read_text(encoding="utf-8-sig")), measured)
    for filename, digest, source in (("migracion.json", measured, "trip-a2"),
                                     ("migracion-final.json", release, "check-a1")):
        data = json.loads((folder / filename).read_text(encoding="utf-8-sig"))
        check_migration(data, digest)
        table = "viajes" if source == "trip-a2" else "verificacion"
        require(data["source"] == source and {row["jarSHA256"] for row in records(folder, table)
                                              if row["run"] == source} == {data["base"]}, (filename, "source"))
        require(data["mods"] == {k: v["version"] for k, v in manifest.items() if k != "zip"}, (filename, "mods"))
    restarts = json.loads((folder / "reinicios.json").read_text(encoding="utf-8-sig"))
    check_migration(restarts, release, legacy=False)
    require(restarts["source"] == "check-b1" and restarts["base"] == release, "restart world")
    require(restarts["zipSHA256"] == manifest["zip"]["sha256"] and
            restarts["modSHA256"] == {m: manifest[m]["sha256"] for m in MODS}, "restart mod files")
    plans = json.loads((folder / "planos.json").read_text(encoding="utf-8-sig"))
    counts = plans["counts"]
    require(plans["jarSHA256"] == release and counts["plans"] == 8315 and counts["primaryHuts"] == 5782,
            "blueprint scan")
    require(counts["primaryHuts"] + counts["inferred"] + counts["nestedOnly"] == counts["withHuts"] and
            counts["inferred"] == 0 and len(set(plans["levelZero"])) == 3, "hut anchor coverage")
    saved = records(folder, "guardados")
    check_saves(saved, measured)
    tests = records(folder, "pruebas")
    require(Counter((r["suite"], r["module"]) for r in tests) ==
            {("GameTest", "minecolonies"): 285, ("JUnit", "blockui"): 9, ("JUnit", "minecolonies"): 56},
            "incomplete test inventory")
    require(all(row["result"] == "pass" for row in tests), "failed test")
    require(len({tuple(row.values()) for row in tests}) == len(tests), "duplicate test")
    print(f"Verified {total} pairs, {len(saved)} saves, {len(tests)} tests, four upgrade starts, two release restarts and both two-client sessions.")


if __name__ == "__main__":
    main()
