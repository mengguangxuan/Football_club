"""Window, persistence and frame-level evidence for coach directives."""
import copy
import tempfile
import unittest
from pathlib import Path

import grf_manager as worker
from grf_tactic_fixture import fixture


def rule(action, **filters):
    kind = ("WithBall" if action in ("Dribble", "SwitchPlay", "Cross", "ThroughBall")
            else "Defend" if action == "Press" else "Support")
    return dict(target=dict(kind="Everyone"), tendency="Often",
                instruction=dict(kind=kind, action=action, **filters))


def plan(*rules):
    return dict(rules=list(rules), limits=[])


class DirectiveTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name)

    def run_to(self, start, time, saved=None, **options):
        if saved:
            options.update(snapshot=saved["snapshot"], expectedBefore=saved["status"]["teams"])
        return worker.advance(dict(start=start, targetMs=time, **options), self.path)

    def test_restore_and_trace(self):
        start = fixture()
        directives = plan(rule("Overlap"))
        directives["limits"] = [dict(group=dict(kind="Everyone"), kind="Overlap", maximum=1)]
        start["teams"][0]["directives"] = directives
        trace = dict(side=0, start=0, end=1000)
        clean = self.run_to(start, 36000, sampleMs=1800)
        traced = self.run_to(start, 36000, sampleMs=1800, trace=trace)
        rows = traced.pop("trace")["rows"]
        self.assertTrue(any(r["stage"] == "Started" for r in rows))
        self.assertTrue(any(r["stage"] == "RunX" for r in rows))
        for key in ("status", "events", "frames", "report"):
            self.assertEqual(traced[key], clean[key])
        first = self.run_to(start, 5400)
        last = self.run_to(start, 36000, first)
        self.assertEqual(last["status"], clean["status"])
        self.assertEqual(last["events"] + first["events"], clean["events"])
        # Raw GRF state bytes can vary across identical launches. Compare
        # the behavior after restoration, including in-flight run decisions.
        def follow(result):
            step = self.run_to(start, 90000, result, sampleMs=1800, trace=trace)
            return [step[key] for key in ("status", "events", "frames", "trace")]
        expected = follow(clean)
        self.assertEqual(follow(last), expected)
        self.assertEqual(follow(traced), expected)
        self.assertEqual(last["status"]["teams"][0]["directives"], directives)
        first["status"]["teams"][0]["directives"] = plan()
        with self.assertRaisesRegex(ValueError, "mismatch"):
            self.run_to(start, 36000, first)

    def test_change_and_clear(self):
        start = fixture()
        wide = rule("StayWide", carrier=dict(who=dict(kind="Everyone"), qualified=[5, 11]))
        wide["target"] = dict(kind="FormationPositions", indices=[4])
        start["teams"][0]["directives"] = plan(wide)
        paused = self.run_to(start, 2700000, stopAtRestart=True)
        before = paused["status"]
        slots = list(range(11))
        slots[4] = 11
        def resume(*changes):
            return self.run_to(start, before["matchTimeMs"]+18000, paused,
                               windowId=before["windowId"], changes=list(changes))["status"]["teams"]
        sub = dict(side=0, slots=slots)
        kept = resume(sub)
        self.assertEqual(kept[0]["directives"], plan(wide))
        self.assertEqual(kept[0]["used"], 1)
        self.assertEqual(kept[0]["slots"], slots)
        self.assertEqual(resume(dict(sub, directives=plan()))[0]["directives"], plan())
        away = dict(side=1, slots=list(range(11)), directives=plan(rule("Press")))
        self.assertEqual(resume(away)[1]["directives"], away["directives"])
        bad = [rule("Cross", self=dict(side="Weak")), rule("Press", carrier=dict(who=dict(kind="Everyone"))),
               rule("StayWide", self=dict(within=True)), rule("StayWide", self=dict(within=-1)),
               dict(wide, target=dict(kind="Players", indices=[1, 1])), dict(wide, unexpected=True)]
        for entry in bad:
            invalid = copy.deepcopy(start)
            invalid["teams"][1]["directives"] = plan(entry)
            with self.assertRaises((TypeError, ValueError, RuntimeError)):
                self.run_to(invalid, 3600)
            with self.assertRaises((TypeError, ValueError, RuntimeError)):
                resume(sub, dict(away, directives=plan(entry)))
