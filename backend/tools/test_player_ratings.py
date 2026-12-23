import json
import tempfile
import unittest
from pathlib import Path

from build_player_ratings import rating, records
from player_ratings import estimate, POSITIONS, RATINGS


class PlayerRatings(unittest.TestCase):
    def test_roles_and_age_only(self):
        self.assertEqual(len(RATINGS), 22)
        for position in POSITIONS:
            for age in [None, 16, 24, 40]:
                result = estimate(position, age, {}, {})
                self.assertEqual(result.keys(), RATINGS.keys())
                self.assertTrue(all(.01 <= v <= 1 for v in result.values()))
        self.assertGreater(estimate("Attacker", 22, {}, {})["physical_velocity"],
                           estimate("Attacker", 35, {}, {})["physical_velocity"])

    def test_sample_and_nulls(self):
        def vision(minutes, key):
            return estimate("Midfielder", 26, {}, {"games": {"minutes": minutes},
                            "passes": {"key": key}})["mental_vision"]
        self.assertLess(vision(1800, 0), vision(1800, None))
        self.assertEqual(vision(1800, None), vision(0, None))
        self.assertLess(vision(10, 1), vision(1800, 60))
        self.assertGreater(vision(1800, 60), vision(1800, 6))

    def test_no_fake_evidence(self):
        player = dict(position="Defender", age=22, name="Test")
        entry = rating("a", player, {}, {})
        self.assertEqual((entry["source"], entry["minutes"], entry["competition"]), ("Roster", 0, None))
        body = rating("a", player, {"height": "192 cm"}, {})
        self.assertEqual(body["source"], "BodyProfile")
        self.assertGreater(body["attributes"]["technical_header"], entry["attributes"]["technical_header"])

    def test_duplicates_and_season(self):
        with tempfile.TemporaryDirectory() as tmp:
            def stat(year, mins):
                return dict(league=dict(season=year, id=39), games=dict(minutes=mins))
            p = dict(player=dict(id=7), statistics=[stat(2023, 3000), stat(2024, 15), stat(2024, 800)])
            for i in [1, 2]:
                Path(tmp, f"team1-2024-{i}.json").write_text(json.dumps(dict(get="players", response=[p])))
            _, best = records(Path(tmp), 2024)
            self.assertEqual(best, {"api-football-7": stat(2024, 800)})


if __name__ == "__main__":
    unittest.main()
