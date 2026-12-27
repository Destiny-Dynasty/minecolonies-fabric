"""Small disposable recordings for the offline counter, comparison and report tools."""

import csv
from collections import Counter
import hashlib
import json
from zipfile import ZipFile
from pathlib import Path
import tempfile
import unittest

from analyze import summarize
from check_huts import inspect as inspect_hut
from compare import compare
from report import pairs
from medians import comparison
from verify_results import (MODS, check_anchors, check_builds, check_bundle, check_coverage, check_dispatch,
                            check_mods, check_night, check_progress, check_saves, check_work)


class MetricTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.folder = Path(temp.name)

    def table(self, name, rows):
        path = self.folder / name
        with path.open("w", encoding="utf-8", newline="") as stream:
            writer = csv.DictWriter(stream, rows[0].keys())
            writer.writeheader()
            writer.writerows(rows)
        return path

    def samples(self, label, events=None, dispatch=160, count=10, change=None):
        if events is None:
            events = {"Tick": count}
        rows = []
        for i in range(count):
            row = dict(startNs=i * 50_000_000, elapsedNs=(i + 1) * 1_000_000, cpuNs=500_000,
                       bytes=400, posts=0, dispatchBytes=dispatch, dispatchNs=3000,
                       gcCount=2, gcMs=8, workers=1, workerCpuNs=4_000_000, workerBytes=5000,
                       windowCpuNs=30_000_000, processCpuNs=230_000_000)
            rows.append(row)
        rows[0]["posts"] = sum(events.values())
        if change:
            rows[-1].update(change)
        self.table(label + "-events.csv", [dict(event=k, posts=n) for k, n in events.items()])
        return self.table(label + ".csv", rows)

    def test_event_and_window_denominators(self):
        result = summarize(self.samples("a", {"Tick": 20}))
        self.assertEqual(result["samples"], 10)
        self.assertEqual(result["rate"], 20)
        self.assertEqual(result["threadBytes"], 400)
        self.assertEqual(result["bytesPerEvent"], 80)
        self.assertEqual(result["busBytes"], 160)
        self.assertEqual(result["gcMs"], 8)
        self.assertEqual(result["workerBytesPerTick"], 500)
        self.assertEqual(result["workerCpuMsPerTick"], 0.4)
        self.assertEqual(result["threadMsIncludingGaps"], 3)
        self.assertEqual(result["processCores"], 0.5)
        self.assertEqual(result["ms50"], 5)
        self.assertEqual(result["ms99"], 9)
        self.assertEqual(result["interval99"], 50)

    def test_empty_bus_has_no_bytes_per_event(self):
        self.assertIsNone(summarize(self.samples("empty", {"Tick": 0}, 0))["bytesPerEvent"])

    def test_slow_calls_use_unrounded_time_and_matching_dispatch(self):
        for duration, count in ((50_000_000, 0), (50_000_001, 1)):
            sample = summarize(self.samples("slow", change={"elapsedNs": duration, "dispatchNs": 239000}))
            self.assertEqual(sample["over50"], count)
            self.assertEqual(sample["over50BusMs"], .239 * count)
            self.assertEqual(sample["over50Ms"], 50 * count)
            self.assertEqual(sample["msMax"], 50)
            self.assertEqual(sample["msMean"], 9.5)

    def test_rejects_invalid_windows(self):
        for change in ({"startNs": 1}, {"gcCount": 3}, {"windowCpuNs": 123}):
            with self.subTest(change=change), self.assertRaises(ValueError):
                summarize(self.samples("a", change=change))
        with self.assertRaises(ValueError):
            summarize(self.samples("b", count=1))

    def test_reduction_measured_with_same_event_counts(self):
        report = compare(self.samples("a"), self.samples("b", dispatch=4))
        self.assertEqual(report["changePercent"]["bytesPerEvent"], -97.5)
        self.assertEqual(report["changePercent"]["threadBytes"], 0)

    def test_event_counts_and_types_must_match(self):
        for events in ({"Other": 10}, {"Tick": 9}, {"Tick": 10, "Other": 1}):
            with self.subTest(events=events), self.assertRaises(ValueError):
                compare(self.samples("a"), self.samples("b", events), True, True)
        with self.assertRaises(ValueError):
            compare(self.samples("a"), self.samples("b", count=9))

    def test_rejects_missing_and_duplicate_counts(self):
        a, b = self.samples("a"), self.samples("b")
        for counts in ([9], [5, 5]):
            self.table("b-events.csv", [dict(event="Tick", posts=n) for n in counts])
            with self.assertRaises(ValueError):
                compare(a, b)

    def test_sound_tolerance_is_explicit_and_client_only(self):
        sound = "com.minecolonies.fabric.client.event.sound.PlaySoundEvent"
        a = self.samples("a")
        b = self.samples("b", {"Tick": 10, sound: 1})
        for client, tolerate in ((False, True), (True, False)):
            with self.assertRaises(ValueError):
                compare(a, b, client, tolerate)
        self.assertEqual(compare(a, b, True, True)["incidentalCounts"][sound], [0, 1])
        with self.assertRaises(ValueError):
            compare(a, self.samples("b", {"Tick": 10, sound: 2}), True, True)

    def test_report_pairs_by_keys_and_skips_exclusions(self):
        a = dict(run="a", jar="base", pair=1, side="server", scene="100w", samples=10, accepted=1)
        b = dict(a, run="b", jar="23")
        excluded = [dict(a, pair=2, accepted=0), dict(b, pair="-")]
        rows = list(pairs(self.table("paired.csv", [b, *excluded, a])))
        self.assertEqual(len(rows), 1)
        self.assertEqual((rows[0]["a"]["run"], rows[0]["b"]["run"]), ("a", "b"))
        for invalid in ([b], [a, a, b], [a, dict(b, samples=11)], [a, dict(b, side="client")]):
            with self.subTest(rows=invalid), self.assertRaises(ValueError):
                list(pairs(self.table("invalid.csv", invalid)))

    def test_setting_comparison_uses_the_same_jar_in_both_arms(self):
        a = dict(run="on", jar="23", pair=1, side="client", scene="100w", samples=660,
                 alwaysRenderNameTag="on", permanent=100)
        b = dict(a, run="off", alwaysRenderNameTag="off", permanent=0)
        row, = pairs(self.table("labels.csv", [b, a]))
        self.assertEqual(row["a"]["permanent"], 100)
        self.assertEqual(row["b"]["permanent"], 0)
        for key in ("jar", "jarSHA256", "probeSHA256", "camera", "heap", "JFR", "diagnostics"):
            with self.subTest(key=key), self.assertRaises(ValueError):
                list(pairs(self.table("labels.csv", [{**a, key: "1"}, {**b, key: "2"}])))

    def test_medians_compare_within_pairs_before_aggregation(self):
        values = [({"n": a}, {"n": b}) for a, b in ((1, 2), (10, 10), (100, 250))]
        self.assertEqual(comparison(values, "n", 1), "10,0 → 10,0")
        self.assertEqual(comparison(values, "%n", 1), "100,0 %")
        self.assertEqual(comparison([({"n": 0}, {"n": 2})], "%n", 1), "—")
        self.assertEqual(comparison(values, "missing", 0), "—")

    def test_partial_counter_coverage_is_not_treated_as_zero(self):
        a = dict(gcCount=0, meters=1, progressTicks=20)
        b = dict(gcCount="", meters=1, progressTicks="")
        self.assertEqual(comparison([(a, a), (a, b)], "gcCount", 0), "—")
        self.assertEqual(comparison([(a, b)], "speed", 0), "—")
        self.assertEqual(comparison([(a, a)], "gcCount", 0), "0 → 0")
        with self.assertRaises(ValueError):
            comparison([(a, dict(gcCount="broken"))], "gcCount", 0)

    def test_normalized_throughput(self):
        run = dict(paths="5", rate="20", samples="50", meters="25", progressTicks="100", threadBytes="1048576")
        for key, expected in (("speed", "5"), ("pathRate", "2"), ("mib", "20")):
            self.assertEqual(comparison([(run, run)], key, 0), expected + " → " + expected)

    def test_chart_uses_the_same_normalized_measures_as_the_tables(self):
        a = dict(run="a", jar="base", pair=1, side="server", scene="100w", samples=50,
                 paths=5, rate=20, meters=25, progressTicks=100, threadBytes=1048576)
        b = dict(a, run="b", jar="23", progressTicks=0)
        row, = pairs(self.table("movement.csv", [a, b]))
        self.assertEqual(row["a"]["speed"], 5)
        self.assertEqual(row["b"]["mib"], 20)
        self.assertEqual(row["b"]["pathRate"], 2)
        self.assertNotIn("speed", row["b"])

    def test_drop_both_sides_of_a_pair_or_shorten_both_windows(self):
        windows = {("server", "100i", 1): 400, ("server", "100w", 1): 400}
        check_coverage("verificacion", windows)
        with self.assertRaises(ValueError):
            check_coverage("verificacion", {("server", "100i", 1): 400})
        with self.assertRaises(ValueError):
            check_coverage("verificacion", {**windows, ("server", "100w", 1): 399})

    def test_dispatch_goal_requires_equivalent_work_in_each_pair(self):
        base = dict(run="a", side="client", scene="town", samples=120, rate=60, ClientTickEvent=80,
                    RenderLevelStageEvent=240, PlaySoundEvent=0, bytesPerEvent=100, busBytes=500)
        candidate = dict(base, run="b", rate=30, ClientTickEvent=160, PlaySoundEvent=1, bytesPerEvent=5, busBytes=25)
        check_dispatch(base, candidate)
        for key, value in (("bytesPerEvent", 5.1), ("busBytes", 26), ("busBytes", -1), ("rate", 20),
                           ("RenderLevelStageEvent", 239), ("PlaySoundEvent", 2)):
            with self.subTest(field=key), self.assertRaises(ValueError):
                check_dispatch(base, {**candidate, key: value})

    def test_progress_checks_reject_missing_third_trip_and_dimension_tick(self):
        run = dict(run="a", side="server", scene="100t", samples=10, ServerTickEvent=20, LevelTickEvent=60,
                   alive=100, issued=300, arrived=300, timeouts=0)
        check_progress("viajes", run)
        for key, value in (("arrived", 299), ("alive", 99), ("timeouts", 1), ("LevelTickEvent", 59)):
            with self.subTest(field=key), self.assertRaises(ValueError):
                check_progress("viajes", {**run, key: value})

    def test_client_goals_must_not_come_back_after_label_change(self):
        run = dict(run="b", jar="23", scene="100w", side="client", samples=10, RenderLevelStageEvent=20,
                   tracked=100, roster=100, active=100, goals=0, alwaysRenderNameTag="off", permanent=0)
        check_progress("nombres", run)
        for key, value in (("tracked", 99), ("active", 0), ("goals", 1), ("permanent", 100)):
            with self.subTest(field=key), self.assertRaises(ValueError):
                check_progress("nombres", {**run, key: value})

    def test_installed_mods_are_checked_by_id_version_and_content(self):
        def create(name, mod):
            file = self.folder / name
            with ZipFile(file, "w") as jar:
                jar.writestr("fabric.mod.json", json.dumps(dict(id=mod, version="1")))
            return dict(file=name, version="1", size=file.stat().st_size,
                        sha256=hashlib.sha256(file.read_bytes()).hexdigest())

        manifest = {mod: create(str(i) + ".jar", mod) for i, mod in enumerate(MODS)}
        extra = self.folder / "codex-backups"
        extra.mkdir()
        create("codex-backups/old.jar", "minecolonies")
        create("old.jar.disabled", "minecolonies")
        create("other1.jar", "unrelated")
        create("other2.jar", "unrelated")
        actual, repeated = check_mods(self.folder, manifest)
        self.assertEqual(actual, {mod: "1" for mod in MODS})
        self.assertEqual(repeated, {"unrelated": ["other1.jar", "other2.jar"]})
        with self.assertRaises(ValueError):
            check_mods(self.folder, {**manifest, "blockui": dict(manifest["blockui"], version="2")})
        with self.assertRaises(ValueError):
            check_mods(self.folder, {**manifest, "blockui": dict(manifest["blockui"], sha256="0" * 64)})
        create("duplicate.jar", "minecolonies")
        with self.assertRaises(ValueError):
            check_mods(self.folder, manifest)
        (self.folder / "duplicate.jar").unlink()
        (self.folder / manifest["structurize"]["file"]).unlink()
        with self.assertRaises(ValueError):
            check_mods(self.folder, manifest)

    def test_archive_and_every_nested_jar_must_match(self):
        def artifact(name, content):
            return dict(file=name, size=len(content), sha256=hashlib.sha256(content).hexdigest())

        path = self.folder / "delivery.zip"
        manifest = {}
        with ZipFile(path, "w") as archive:
            for mod in ("minecolonies", "blockui", "structurize", "multipiston", "domum_ornamentum", "fabric-api"):
                manifest[mod] = artifact(mod + ".jar", mod.encode())
                archive.writestr("mods/" + mod + ".jar", mod.encode())
        manifest["zip"] = artifact(path.name, path.read_bytes())
        check_bundle(path, manifest)
        for key in manifest:
            for field, value in (("size", 1), ("sha256", "0" * 64)):
                invalid = {**manifest, key: {**manifest[key], field: value}}
                with self.subTest(mod=key, field=field), self.assertRaises(ValueError):
                    check_bundle(path, invalid)
        with ZipFile(path, "a") as archive:
            archive.writestr("mods/probe.jar", b"unexpected")
        manifest["zip"] = artifact(path.name, path.read_bytes())
        with self.assertRaises(ValueError):
            check_bundle(path, manifest)

    def test_deliveries_must_match_each_work_order_and_the_summary(self):
        rows = [dict(run="work", project=i, jarSHA256="b" * 64, requested=100, stoneAt=120, cobbleAt=140,
                     stoneTicks=20, cobbleTicks=40, done=180, blocks=17, lastQueue=0) for i in range(1, 5)]
        summaries = [dict(run="work", jarSHA256="b" * 64, workTicks=180, deliveryMax=40, delivery50=30, allDelivered=140)]
        check_work(summaries, rows)
        for key, value in (("project", 2), ("stoneTicks", 0), ("cobbleAt", 200), ("done", 130),
                           ("stoneAt", 99), ("blocks", 16), ("lastQueue", 1)):
            with self.subTest(field=key), self.assertRaises(ValueError):
                check_work(summaries, [{**rows[0], key: value}, *rows[1:]])

    def test_night_requires_actual_spawns_and_matching_callbacks(self):
        counts = {"TickEvent$LevelTickEvent": 1440, "TickEvent$ServerTickEvent": 480, "TickEvent$PlayerTickEvent": 240,
                  "MobSpawnEvent$PositionCheck": 3, "EntityJoinLevelEvent": 2}
        row = dict(run="night", events=counts, ticks=240, exit=0, errors=0, sameProperties=True,
                   fabric={"entities": 5}, port={"entities": 5}, initialSpawn="field", spawns="observed",
                   entitiesOnPlatform={"nonPlayerOnPlatform": 1})
        check_night(row)
        for event in counts:
            with self.subTest(event=event), self.assertRaises(ValueError):
                check_night(dict(row, events={**counts, event: 0}))
        with self.assertRaises(ValueError):
            check_night(dict(row, port={"entities": 6}))

    def test_series_of_saves_rejects_duplicates_and_missing_bindings(self):
        rows = [dict(run="test", citizens=100, uuids=100, uniqueUUIDs=100, uniqueIds=100, version="1.0.23",
                     flushMs=20, roundTripMs=50, jarSHA256="a" * 64, attempt=i) for i in range(4)]
        check_saves(rows, "a" * 64)
        for key, value in (("attempt", 1), ("uniqueIds", 99), ("uniqueUUIDs", 99), ("uuids", 0),
                           ("roundTripMs", 10), ("jarSHA256", "a" * 63 + "b")):
            with self.subTest(field=key), self.assertRaises(ValueError):
                check_saves([{**rows[0], key: value}, *rows[1:]], "a" * 64)

    def test_hut_anchor_tier_allows_alias_and_extension_but_detects_wrong_level(self):
        origin = dict(x=1, y=0, z=0)
        tile = dict(origin, id="minecolonies:colonybuilding", blueprintDataProvider=dict(schematicName="miner2.blueprint"))
        plan = dict(optional_data={"structurize": {"primary_offset": origin}}, tile_entities=[tile],
                    size_x=2, size_y=1, size_z=1, palette=[dict(Name="minecraft:air"),
                    dict(Name="minecolonies:blockhutminer")], blocks=[1])
        counts = Counter()
        inspect_hut("pack9/alternative2.blueprint", plan, counts, [])
        self.assertEqual(counts, Counter(withHuts=1, primaryHuts=1, aliases=1, withExtension=1, aboveOne=1))
        for path in ("pack2/miner1.blueprint", "miner.blueprint"):
            with self.subTest(path=path), self.assertRaises(ValueError):
                inspect_hut(path, plan, Counter(), [])
        for key, value in (("blocks", [65536]), ("tile_entities", [tile, tile]), ("size_x", 1)):
            with self.subTest(field=key), self.assertRaises(ValueError):
                inspect_hut("miner2.blueprint", {**plan, key: value}, Counter(), [])

    def test_secondary_huts_do_not_determine_the_level_of_a_plan(self):
        tile = dict(x=0, y=1, z=0, id="minecolonies:colonybuilding")
        plan = dict(optional_data={"structurize": {"primary_offset": dict(x=0, y=0, z=0)}}, tile_entities=[tile])
        counts = Counter()
        inspect_hut("decoration.blueprint", plan, counts, [])
        self.assertEqual(counts, Counter(withHuts=1, nestedOnly=1))

    def test_recording_and_release_compare_full_hashes(self):
        a = dict(run="a", jar="base", pair=1, side="server", scene="jobs", samples=10,
                 jarSHA256="a" * 64, JFR="1")
        b = dict(a, run="b", jar="23", jarSHA256="b" * 64)
        path = self.table("work.csv", [a, b])
        row, = pairs(path, b["jarSHA256"])
        self.assertTrue(row["jfr"])
        self.assertTrue(row["release"])
        row, = pairs(path, "b" * 63 + "0", b["jarSHA256"])
        self.assertFalse(row["release"])
        self.assertTrue(row["measured"])

    def test_build_comparison_requires_a_contiguous_history_and_the_listed_classes(self):
        def delta(before, after, names):
            changes = {name + ".class": {"before": "d" * 64, "after": "e" * 64} for name in names}
            return dict(beforeSHA256=before, afterSHA256=after, changed=changes,
                        entriesBefore=16, entriesAfter=16, sameFiles=16 - len(changes))

        original, measured, release = "a" * 64, "b" * 64, "c" * 64
        render = delta(original, measured, ["RackBakedModel"])
        placement = delta(measured, release, ["AbstractBlockHut", "AbstractSchematicProvider", "BlueprintMapping",
                                             "TileEntityColonyBuilding", "MineColoniesCreativePlacementGameTests",
                                             "MineColoniesStructureGameTests"])
        self.assertEqual(check_builds(render, placement, release), measured)
        for field, value in (("beforeSHA256", original), ("entriesAfter", 20), ("sameFiles", 9)):
            with self.subTest(field=field), self.assertRaises(ValueError):
                check_builds(render, {**placement, field: value}, release)
        with self.assertRaises(ValueError):
            check_builds(delta(original, measured, ["Other"]), placement, release)

    def test_checked_placement_must_cover_the_second_level_and_restart(self):
        stages = [dict(phase=phase, count=count, saved=True, exit=0, assertions=checks)
                  for phase, count, checks in [
                      ("prepare", 1, ["Persistence phase claims_prepare"]),
                      ("verify", 1, ["Persistence phase claims_verify", "Persistence phase claims_mixed_roundtrip"]),
                      ("remove", 1, ["Persistence phase claims_remove"]),
                      ("verify-removed", 5, ["Persistence phase claims_verify_removed", "Citizen right-click dispatch",
                                             "Creative placement creative_miner_pretty",
                                             "Creative placement creative_miner_complete",
                                             "Creative placement creative_miner_pretty_2"])]]
        stages[-1]["renamedAndBound"] = 1
        report = dict(jarSHA256="test", stages=stages)
        check_anchors(report, "test")
        for field, value in (("saved", False), ("renamedAndBound", 0), ("assertions", stages[-1]["assertions"][:-1])):
            with self.subTest(field=field), self.assertRaises(ValueError):
                check_anchors(dict(report, stages=stages[:-1] + [{**stages[-1], field: value}]), "test")
        with self.assertRaises(ValueError):
            check_anchors(report, "different")


if __name__ == "__main__":
    unittest.main()
