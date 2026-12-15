"""Run with the GRF virtual environment from backend/tools."""

import unittest

from grf_match import confirmed_events, possession_change, step_events


def records(step, kinds, score=(0, 0)):
    facts = [(kind, 0, 7, 3, "IntentionalKick", 0, 0) for kind in kinds]
    return list(step_events(facts, step * 5, step, (0, 0), score))


class GrfFactsTest(unittest.TestCase):
    def test_loose_ball_preserves_owner_but_restarts_do_not(self):
        away = {"phase": {"OpenPlay": {}}, "ownerSide": 1}
        loose = dict(away, ownerSide=-1)
        restart = dict(away, phase={"Preparing": {"kind": "ThrowIn"}})
        self.assertEqual(possession_change(0, loose, False), (0, False))
        self.assertEqual(possession_change(0, away, False), (1, True))
        self.assertEqual(possession_change(0, restart, False), (-1, False))
        self.assertEqual(possession_change(0, away, True), (-1, False))
        self.assertEqual(possession_change(-1, away, False), (1, False))

    def test_score_is_counted_once(self):
        shot, goal = records(1, ["Shot", "Goal"], (1, 0))
        self.assertEqual(shot["point"], {"x": 50, "y": 50})
        self.assertEqual((goal["side"], goal["player"]), (0, 7))
        own, = records(1, ["OwnGoal"], (0, 1))
        self.assertEqual((own["side"], own["player"]), (1, 7))
        unknown, = records(1, [], (1, 0))
        self.assertIsNone(unknown["player"])
        with self.assertRaises(ValueError):
            records(1, ["Goal"], (0, 1))

    def test_delayed_decision_preserves_order(self):
        events = records(1, ["FoulCandidate", "Touch"]) + records(2, ["Foul", "Yellow"])
        self.assertEqual([(e["kind"], e["step"]) for e in confirmed_events(events)],
                         [("Foul", 1), ("Touch", 1), ("Yellow", 2)])

    def test_only_confirmed_fouls_are_counted(self):
        events = records(1, ["FoulCandidate", "AdvantagePlayed", "FoulCandidate"])
        self.assertEqual([e["kind"] for e in confirmed_events(events)], ["AdvantagePlayed"])
        self.assertEqual([e["kind"] for e in confirmed_events(records(2, ["Foul", "Red"]))],
                         ["Foul", "Red"])


if __name__ == "__main__":
    unittest.main()
