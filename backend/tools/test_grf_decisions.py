"""Compare the actual C++ decision inputs separately from match outcomes."""
from pathlib import Path
import tempfile
import unittest

from grf_tactic_fixture import expanded_fixture, fixture
from test_grf_directives import plan, rule
import grf_manager as worker


class DecisionTest(unittest.TestCase):
    def decisions(self, start, action, until):
        for team in start["teams"]:
            team["directives"] = plan(rule(action))
        request = dict(start=start, targetMs=until, trace=dict(side=0, start=0, end=30000))
        with tempfile.TemporaryDirectory() as directory:
            trace = worker.advance(request, Path(directory))["trace"]
        self.assertFalse(trace["truncated"])
        return [r for r in trace["rows"] if r.get("action") == action]

    def test_movement(self):
        rows = self.decisions(fixture(), "StayWide", 18000)
        self.assertTrue(any(abs(r["after"]) > abs(r["before"]) for r in rows))
        rows = self.decisions(fixture(), "DropDeep", 90000)
        self.assertTrue(any(r["stage"] == "RunX" and r["after"] < r["before"] for r in rows))
        rows = self.decisions(fixture(), "Press", 108000)
        self.assertTrue(any(abs(r["after"] - 1.2*r["before"]) < 1e-5 for r in rows))

    def test_ball_choices(self):
        rows = self.decisions(fixture(), "Dribble", 18000)
        self.assertTrue(any(abs(r["after"] - r["before"] - .05) < 1e-5 for r in rows))
        for action, seed in (("Cross", 42), ("SwitchPlay", 1)):
            start = expanded_fixture(seed)
            if action == "SwitchPlay":
                for team in start["teams"]:
                    team["tactics"].update(offenseWidth=1., defenseWidth=.1, defenseDepth=.1)
                    for i in (1, 4, 8, 9):
                        team["formation"][i]["y"] = 5 if i in (1, 8) else 95
            # Keep opponent decisions neutral for the fixed receiving opportunities.
            start["teams"][0]["directives"] = plan(rule(action))
            with tempfile.TemporaryDirectory() as directory:
                response = worker.advance(dict(start=start, targetMs=450000,
                    trace=dict(side=0, start=0, end=30000)), Path(directory))
            rows = response["trace"]["rows"]
            self.assertTrue(any(r.get("action") == action and r["stage"] == "PassScore"
                                and abs(r["after"] - r["before"] - .08) < 1e-5 for r in rows), action)

    def test_through_ball_and_run_in_behind(self):
        start = expanded_fixture(19)
        send = rule("ThroughBall")
        send["target"] = dict(kind="Players", indices=[7])
        sprint = rule("RunInBehind", carrier=dict(who=send["target"]))
        sprint["target"] = dict(kind="Players", indices=[9])
        pair = plan(send, sprint)
        start["teams"][0]["directives"] = pair
        with tempfile.TemporaryDirectory() as directory:
            result = worker.advance(dict(start=start, targetMs=270000,
                trace=dict(side=0, start=0, end=30000)), Path(directory))
        self.assertEqual(result["status"]["teams"][0]["directives"], pair)
        rows = result["trace"]["rows"]
        self.assertTrue(any(r["squadIndex"] == 9 and r["stage"] == "RunX"
                            and r["action"] == "RunInBehind" and r["after"] > r["before"]
                            for r in rows))
        self.assertTrue(any(r["squadIndex"] == 7 and r["stage"] == "PassScore"
                            and r["action"] == "ThroughBall"
                            and abs(r["after"] - r["before"] - .08) < 1e-5 for r in rows))
