import tempfile
import unittest
from pathlib import Path

from grf_rehearsal import simulate
from grf_tactic_fixture import expanded_fixture
from test_grf_directives import rule, plan


class RehearsalTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)
        start = expanded_fixture()
        start["statistics"] = False
        spots = [[dict(point=dict(x=100-s["x"] if side else s["x"], y=100-s["y"] if side else s["y"]))
                  for s in team["formation"]] for side, team in enumerate(start["teams"])]
        spots[0][10] = dict(point=dict(x=70, y=31), velocity=dict(x=3, y=1))
        self.request = dict(start=start, spots=spots, owner=0, holder=5, age=0, difference=0)

    def test_frame_zero_and_motion(self):
        result = simulate(self.request, self.folder)
        self.assertEqual(result, simulate(self.request, self.folder))
        self.assertEqual(set(result), {"frames", "decisions", "outcome"})
        frames = result["frames"]
        first = frames[0]
        self.assertEqual((first["owner"], first["holder"]), (0, 5))
        self.assertEqual(first["players"][10], dict(x=70, y=31))
        self.assertEqual(first["opponents"][5], dict(x=71, y=50))
        self.assertEqual(frames[-1]["ms"], 8000)
        self.assertTrue(all(a["ms"] < b["ms"] for a, b in zip(frames, frames[1:])))
        for line in ("players", "opponents"):
            self.assertTrue(all(a != b for a,b in zip(first[line], frames[-1][line])))
        away = simulate(dict(self.request, owner=1, holder=7, age=300, difference=-1), self.folder)
        self.assertEqual((away["frames"][0]["owner"], away["frames"][0]["holder"]), (1, 7))

    def test_real_transition_and_phase(self):
        self.request["start"]["teams"][0]["directives"] = plan(rule("Overlap", phase="Transition"))
        def starts(age):
            rows = simulate(dict(self.request, age=age), self.folder)["decisions"]
            return [r for r in rows if r["ms"] <= 100 and r["stage"] == "Started"]
        self.assertTrue(starts(0))
        self.assertFalse(starts(300))

    def test_invalid_start(self):
        for bad in (dict(owner=2), dict(holder=11), dict(age=-1)):
            with self.assertRaises((ValueError, RuntimeError)):
                simulate(dict(self.request, **bad), self.folder)
        self.request["spots"][0][0]["point"]["x"] = -1
        with self.assertRaises((ValueError, RuntimeError)):
            simulate(self.request, self.folder)
