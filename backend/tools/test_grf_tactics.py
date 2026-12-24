"""Each coefficient must reach the AI, including after a manager window."""
from pathlib import Path
import tempfile
import unittest

import grf_manager as worker
from grf_tactic_fixture import fixture, instructions


class TacticTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name)

    def targets(self, key, value):
        start = fixture()
        side = int(key.startswith("defense"))
        start["teams"][side]["tactics"][key] = value
        game = worker.create(start, self.path)
        try:
            native = game._env
            native.advance_manager(1800, False)
            self.assertEqual(native.get_info().ball_owned_team, 0)
            players = native.manager_status(True)["teams"][side]["players"]
            return [p["target"] for p in players if "target" in p]
        finally:
            game.close()

    def test_position_inputs(self):
        for key in instructions():
            if key.startswith("dribble"):
                continue
            with self.subTest(key=key):
                low, high = self.targets(key, 0), self.targets(key, 1)
                self.assertEqual((len(low), len(high)), (10, 10))
                self.assertGreater(max(abs(x-y) for p, q in zip(low, high)
                                       for x, y in zip(p, q)), .01)

    def test_dribble_inputs(self):
        def play(key, value):
            start = fixture()
            start["teams"][0]["tactics"][key] = value
            return worker.advance(dict(start=start, targetMs=120000, sampleMs=1800), self.path)["frames"]

        for key in ("dribbleCenterMagnet", "dribbleOffensiveness"):
            with self.subTest(key=key):
                self.assertNotEqual(play(key, 0), play(key, 1))

    def test_window_and_reload(self):
        start = fixture()
        pause = worker.advance(dict(start=start, targetMs=5400000, stopAtRestart=True), self.path)
        time = pause["status"]["matchTimeMs"]
        values = {key: i / 15 for i, key in enumerate(instructions())}
        change = dict(side=1, slots=list(range(11)), tactics=values)
        request = dict(start=start, expectedBefore=pause["status"]["teams"], snapshot=pause["snapshot"], targetMs=time + 18000,
                       windowId=pause["status"]["windowId"], changes=[change])
        for bad in (True, None, 1.001, "0.5"):
            change["tactics"] = dict(values, dribbleOffensiveness=bad)
            with self.assertRaises((TypeError, ValueError, RuntimeError)):
                worker.advance(request, self.path)
        change["tactics"] = values
        applied = worker.advance(request, self.path)
        restored = worker.advance(dict(start=start, expectedBefore=applied["status"]["teams"], snapshot=applied["snapshot"],
                                       targetMs=time + 36000), self.path)
        for result in (applied, restored):
            for side, expected in enumerate((instructions(), values)):
                actual = result["status"]["teams"][side]["tactics"]
                self.assertEqual(actual.keys(), expected.keys())
                for key, value in expected.items():
                    self.assertAlmostEqual(actual[key], value, delta=1e-6, msg=key)
