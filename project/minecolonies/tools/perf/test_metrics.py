"""Small disposable recordings for the offline counter, comparison and report tools."""

import csv
from pathlib import Path
import tempfile
import unittest

from analyze import summarize
from compare import compare
from report import pairs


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


if __name__ == "__main__":
    unittest.main()
