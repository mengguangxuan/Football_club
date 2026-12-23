"""Run with the native manager build. Each test creates its own match."""
import base64
from collections import Counter
import json
import math
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import unittest

import grf_manager as worker


def fixture(seed=42, bench=2):
    source = Path(__file__).resolve().parents[1] / "football/third_party/gfootball_engine/src/utils.hpp"
    enum = source.read_text().split("enum PlayerStat {")[1].split("player_stat_max")[0]
    keys = re.findall(r"\b\w+_\w+\b", enum)
    assert len(set(keys)) == 22
    positions = [(3, 50, "GK"), (21, 13, "LB"), (18, 36, "CB"), (18, 64, "CB"),
                 (21, 87, "RB"), (29, 50, "DM"), (36, 35, "CM"), (36, 65, "CM"),
                 (43, 12, "LM"), (43, 88, "RM"), (49, 50, "CF")]
    # Pin the reference coordinates of the historical event replay fixtures.
    formation = [dict(x=x, y=y, role=role, referenceX=x / 50 - 1) for x, y, role in positions]
    teams = []
    for side, n in enumerate((11 + bench, 11)):
        squad = [{key: round(.55 + side * .04 + i * .01 + k * .002, 3)
                  for k, key in reversed(list(enumerate(keys)))} for i in range(n)]
        teams.append(dict(formation=[slot.copy() for slot in formation], squad=squad,
                          tactics=dict(defenseWidth=.70, offenseDepth=.34)))
    # Preserve fixed event checkpoints at the original GRF clock scale.
    return dict(protocol=worker.PROTOCOL, seed=seed, match="test", teams=teams, durationFactor=.0554)


def expanded_fixture(seed=42):
    start = fixture(seed)
    for team in start["teams"]:
        for slot in team["formation"][1:]:
            slot["referenceX"] = (slot["x"] - 33.5) / 16
    return start


class ManagerTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name)

    def game(self, start):
        game = worker.create(start, self.path)
        self.addCleanup(game.close)
        return game

    def test_manager_duration(self):
        start = fixture()
        del start["durationFactor"]  # Use the production clock.
        for factor in (0, 0.5):
            with self.assertRaises((ValueError, RuntimeError)):
                self.game(dict(start, durationFactor=factor))
        first = self.run_worker(dict(start=start, targetMs=300000))
        self.assertEqual(first["status"]["matchTimeMs"], 300000)
        self.assertGreaterEqual(first["status"]["physicsTick"], 10000)
        pause = self.run_worker(dict(start=start, snapshot=first["snapshot"],
                                     targetMs=5400000, stopAtRestart=True))
        self.assertEqual(pause["status"]["reason"], "Restart")
        change = dict(side=0, slots=list(range(11)), tactics=dict(defenseWidth=.4, offenseDepth=.7))
        half = self.run_worker(dict(start=start, snapshot=pause["snapshot"], targetMs=5400000,
                                    windowId=pause["status"]["windowId"], changes=[change]))
        self.assertEqual(half["confirmedMs"], pause["status"]["matchTimeMs"])
        self.assert_tactics(half["status"], 0, .4, .7)
        self.assertEqual((half["status"]["phase"], half["status"]["matchTimeMs"]), ("HalfTime", 2700000))
        slots = list(range(11))
        slots[5] = 11
        final = self.run_worker(dict(start=start, snapshot=half["snapshot"], targetMs=5400000,
                                     windowId=half["status"]["windowId"], changes=[dict(side=0, slots=slots)]))
        status = final["status"]
        self.assertEqual((status["phase"], status["matchTimeMs"]), ("FullTime", 5400000))
        self.assertEqual(status["teams"][0]["slots"], slots)
        self.assertEqual(status["teams"][0]["players"][11]["playedMs"], 2700000)
        self.assertGreaterEqual(status["physicsTick"], 180000)
        self.assertTrue(1500000 < final["report"]["openPlayMs"] <= 1800000)
        self.check_spatial(final["report"])

    def test_attributes(self):
        for seed in (42, 43):
            start = fixture(seed, 12)
            game = self.game(start)
            status = game._env.manager_status(True)
            self.assertEqual(status["phase"], "PreMatch")
            for actual, expected in zip(status["teams"], start["teams"], strict=True):
                self.assertEqual(len(actual["slots"]), 11)
                for i, attrs in enumerate(expected["squad"]):
                    player = actual["players"][i]
                    self.assertEqual(player["active"], i < 11)
                    self.assertAlmostEqual(player["cachedVelocity"], attrs["physical_velocity"], delta=1e-6)
                    for k, v in attrs.items():
                        self.assertAlmostEqual(player["attributes"][k], v, delta=1e-6)

    def test_invalid(self):
        for bad in (None, True, 1.1, 0.0):
            start = fixture()
            start["teams"][0]["squad"][11]["technical_shot"] = bad
            with self.assertRaises((ValueError, RuntimeError, TypeError)):
                self.game(start)
        with self.assertRaises(ValueError):
            json.loads('{"x":1,"x":2}', object_pairs_hook=worker.unique_object)

    def assert_tactics(self, status, side, width, depth):
        actual = status["teams"][side]["tactics"]
        self.assertAlmostEqual(actual["defenseWidth"], width, delta=1e-6)
        self.assertAlmostEqual(actual["offenseDepth"], depth, delta=1e-6)

    def test_opening_tactics(self):
        start = fixture()
        start["teams"][0]["tactics"] = dict(defenseWidth=0, offenseDepth=.83)
        start["teams"][1]["tactics"] = dict(defenseWidth=.1234567, offenseDepth=1)
        native = self.game(start)._env
        status = native.manager_status(False)
        self.assertEqual(status["physicsTick"], 0)
        self.assert_tactics(status, 0, 0, .83)
        self.assert_tactics(status, 1, .1234567, 1)
        for bad in (True, -1e-10, 1.00000001, "0.75"):
            start["teams"][1]["tactics"]["offenseDepth"] = bad
            with self.assertRaises((ValueError, RuntimeError, TypeError)):
                self.game(start)
        for bad in (dict(defenseWidth=.5), dict(defenseWidth=.5, offenseDepth=.3, extra=.1)):
            start["teams"][1]["tactics"] = bad
            with self.assertRaises((ValueError, RuntimeError, TypeError)):
                self.game(start)

    def test_reference_depth(self):
        def sample(expanded):
            start = expanded_fixture() if expanded else fixture()
            native = self.game(start)._env
            kickoff = worker.frame(native, native.advance_manager(0, False))
            self.assertEqual(kickoff["ms"], 0)
            for side, players in enumerate(kickoff["teams"]):
                self.assertTrue(all(p["x"] * (1 if side else -1) >= 0 for p in players))
            native.advance_manager(1800, False)
            teams = native.manager_status(True)["teams"]
            depths = []
            for team in teams:
                xs = [p["target"][0] for p in team["players"] if "target" in p]
                self.assertEqual(len(xs), 10)
                depths.append(max(xs) - min(xs))
            return kickoff, depths

        kickoff, compact = sample(False)
        expanded_kickoff, expanded = sample(True)
        self.assertEqual(kickoff, expanded_kickoff)
        for before, after in zip(compact, expanded):
            self.assertGreater(after, before)
        start = fixture()
        start["teams"][0]["formation"][1]["referenceX"] = 1.1
        with self.assertRaises((ValueError, RuntimeError)):
            self.game(start)

    def test_open_play_shape(self):
        # Sample actual positions, including ball carriers and pressing players.
        # Allow temporary breaks in shape. Only sustained drift is a regression.
        native = self.game(expanded_fixture())._env
        samples = split = inverted = crowded = 0
        width = 0.0
        for ms in range(18000, 1800001, 3600):
            native.advance_manager(ms, False)
            info = native.get_info()
            if int(info.game_mode) != 0:
                continue
            for sign, players in ((1, info.left_team), (-1, info.right_team)):
                x = [sign * p.position[0] * 54.4 for p in players]
                y = [p.position[1] * 83.6 for p in players]
                samples += 1
                split += abs(x[2] - x[3]) > 15
                inverted += x[10] < x[5]
                width += max(y[1:]) - min(y[1:])
                crowded += sum(math.hypot(x[i] - x[j], y[i] - y[j]) < 5
                               for i in range(1, 11) for j in range(1, i))
        self.assertGreater(samples, 800)
        self.assertLess(split / samples, .05)
        self.assertLess(inverted / samples, .05)
        self.assertGreater(width / samples, 38)
        self.assertLess(crowded / samples, .45)

    def test_counter_after_recovery(self):
        def shot(state):
            self.assertEqual(state["physicsTick"], 21893)

        report = self.replay_checkpoints(expanded_fixture(16), {3787740: shot})
        self.check_attacks(report)
        loss = next(t for t in report["teams"][0]["movement"]["turnovers"]
                    if t["opponentPhase"] == 13)
        self.assertEqual((loss["shotsAgainst"], loss["goalAgainst"], loss["counterAttack"]),
                         (1, True, True))

    def test_reference_change(self):
        start = fixture()
        pause = worker.advance(dict(start=start, targetMs=5400000, stopAtRestart=True), self.path)
        status = pause["status"]
        def resume(formation):
            change = dict(side=0, slots=list(range(11)), formation=formation)
            return worker.advance(dict(start=start, snapshot=pause["snapshot"], changes=[change],
                targetMs=status["matchTimeMs"] + 30000, windowId=status["windowId"],
                sampleMs=1000), self.path)["frames"]

        original = start["teams"][0]["formation"]
        changed = [original[0]] + [dict(s, referenceX=(s["x"] - 33.5) / 16) for s in original[1:]]
        with self.assertRaises((ValueError, RuntimeError)):
            resume([dict(changed[0], referenceX=-2)] + changed[1:])
        self.assertNotEqual(resume(original)[-1]["teams"][0], resume(changed)[-1]["teams"][0])

    def test_target_spans(self):
        # Seed 42 starts in open play with the home side in possession at 1800 ms.
        # The diagnostic reads AI targets, excluding keepers and dead balls.
        def span(side, axis, width, depth):
            start = fixture(42)
            start["teams"][side]["tactics"] = dict(defenseWidth=width, offenseDepth=depth)
            native = self.game(start)._env
            native.advance_manager(1800, False)
            state = native.manager_status(True)
            self.assertEqual(native.get_info().ball_owned_team, 0)
            points = [p["target"] for p in state["teams"][side]["players"] if "target" in p]
            self.assertEqual(len(points), 10)
            values = [point[axis] for point in points]
            self.assertLess(max(map(abs, values)), (52.5, 34)[axis])
            return max(values) - min(values)

        self.assertGreater(span(1, 1, 1, .34), span(1, 1, 0, .34))
        self.assertGreater(span(0, 0, .70, 1), span(0, 0, .70, 0))

    def test_tactic_delta(self):
        start = fixture()
        pause = worker.advance(dict(start=start, targetMs=5400000, stopAtRestart=True), self.path)
        status = pause["status"]
        self.assertEqual(status["reason"], "Restart")
        slots = list(range(11))
        unchanged = dict(side=0, slots=slots, tactics=start["teams"][0]["tactics"])
        def resume(changes):
            return worker.advance(dict(start=start, snapshot=pause["snapshot"], changes=changes,
                targetMs=status["matchTimeMs"] + 180000, windowId=status["windowId"], sampleMs=5000), self.path)
        empty = resume([])
        for change in (dict(side=0, slots=slots), unchanged):
            result = resume([change])
            for field in ("status", "frames", "events"):
                self.assertEqual(result[field], empty[field])
        sub = resume([dict(side=0, slots=slots[:-1] + [11])])
        self.assertEqual(sub["status"]["teams"][0]["used"], 1)
        self.assert_tactics(sub["status"], 0, .70, .34)
        for width, depth in ((0, .34), (.70, 1)):
            changed = resume([dict(side=0, slots=slots, tactics=dict(defenseWidth=width, offenseDepth=depth))])
            self.assertEqual(changed["confirmedMs"], status["matchTimeMs"])
            self.assertEqual(changed["status"]["teams"][0]["used"], 0)
            self.assert_tactics(changed["status"], 0, width, depth)
            self.assert_tactics(changed["status"], 1, .70, .34)
            self.assertNotEqual(changed["frames"], empty["frames"])
        with self.assertRaises((ValueError, RuntimeError)):
            resume([dict(side=0, slots=slots, tactics=dict(defenseWidth=1, offenseDepth=.34)),
                    dict(side=1, slots=slots, tactics=dict(defenseWidth=.3, offenseDepth=1.00000001))])
        start["teams"][0]["tactics"]["defenseWidth"] = .2
        with self.assertRaises(ValueError):
            resume([])

    def test_away_tactics(self):
        start = fixture()
        start["teams"][0]["tactics"] = dict(defenseWidth=.8, offenseDepth=.6)
        start["teams"][1]["tactics"] = dict(defenseWidth=.3, offenseDepth=.9)
        half = self.run_worker(dict(start=start, targetMs=5400000))
        self.assert_tactics(half["status"], 0, .8, .6)
        self.assert_tactics(half["status"], 1, .3, .9)
        changes = [dict(side=1, slots=list(range(11)), tactics=dict(defenseWidth=.3, offenseDepth=.2))]
        second = self.run_worker(dict(start=start, targetMs=3100000, snapshot=half["snapshot"],
                                      windowId=half["status"]["windowId"], changes=changes))
        self.assertEqual(second["confirmedMs"], 2700000)
        restored = self.run_worker(dict(start=start, targetMs=3200000, snapshot=second["snapshot"]))
        for state in (second, restored):
            self.assert_tactics(state["status"], 0, .8, .6)
            self.assert_tactics(state["status"], 1, .3, .2)
            self.assertEqual(state["status"]["teams"][1]["used"], 0)

    def test_interval(self):
        native = self.game(fixture())._env
        half = native.advance_manager(5400000, False)
        self.assertEqual((half["phase"], half["matchTimeMs"]), ("HalfTime", 2700000))
        self.assertEqual(half, native.advance_manager(5400000, True))
        window = half["windowId"]
        ids = list(range(11))
        ids[8] = 11
        with self.assertRaises((ValueError, RuntimeError)):
            native.resume_manager(window, [dict(side=0, slots=ids), dict(side=1, slots=ids)])
        self.assertEqual(half, native.manager_status(False))
        new = native.resume_manager(window, [dict(side=0, slots=ids)])
        self.assertEqual(new["phase"], "2ndHalf")
        team = new["teams"][0]
        self.assertEqual(team["slots"], ids)
        self.assertEqual(team["players"][8]["left"], 2700000)
        self.assertEqual(team["players"][11]["entered"], 2700000)
        self.assertEqual(team["players"][11]["fitness"], 1)
        self.assertAlmostEqual(team["players"][1]["fitness"],
                               min(1, half["teams"][0]["players"][1]["fitness"] + .1))
        with self.assertRaises((ValueError, RuntimeError)):
            native.resume_manager(window, [])

    def test_restart(self):
        native = self.game(fixture(42))._env
        first = native.advance_manager(5400000, True)
        self.assertEqual(first["reason"], "Restart")
        self.assertEqual(first["phase"], "1stHalf")
        resumed = native.resume_manager(first["windowId"], [])
        self.assertEqual(resumed["matchTimeMs"], first["matchTimeMs"])
        self.assertEqual(resumed["windowId"], 0)
        self.assertEqual(resumed["teams"], first["teams"])

    def test_switches(self):
        tracks = []
        for stats in (False, True):
            for interval in (0, 5000):
                start = dict(fixture(43), statistics=stats)
                result = worker.advance(dict(start=start, targetMs=420000, sampleMs=interval), self.path)
                status = result["status"]
                self.assertEqual(bool(result["frames"]), bool(interval))
                self.assertEqual("shots" in status["teams"][0], stats)
                restored = self.game(start)
                restored.set_state(base64.b64decode(result["snapshot"]["state"]))
                tracks.append((status["score"], status["physicsTick"],
                               worker.frame(restored._env, status)))
        self.assertTrue(all(track == tracks[0] for track in tracks))

    def test_full_match_statistics_independence(self):
        # Same decisions, including a substitute and a snapshot across half-time.
        def play(enabled):
            start = dict(fixture(42), statistics=enabled)
            first = worker.advance(dict(start=start, targetMs=5400000, sampleMs=5000), self.path)
            self.assertEqual(first["status"]["phase"], "HalfTime")
            slots = list(range(11))
            slots[8] = 11
            last = worker.advance(dict(start=start, targetMs=5400000, sampleMs=5000,
                                       snapshot=first["snapshot"], windowId=first["status"]["windowId"],
                                       changes=[dict(side=0, slots=slots)]), self.path)
            self.assertEqual(last["status"]["phase"], "FullTime")
            self.assertEqual(last["report"] is not None, enabled)
            events = first["events"] + last["events"]
            self.assertEqual(any(e[0] == "Shot" for e in events), enabled)
            if enabled:
                self.assertEqual(events, last["report"]["events"])
            # Shot events advance the private sequence only when statistics are enabled.
            common = [e[:-1] for e in events if e[0] != "Shot"]
            return first["frames"] + last["frames"], common, first["status"], last["status"]

        measured = play(True)
        baseline = play(False)
        self.assertEqual(len(measured[0]), len(baseline[0]))
        for frame, expected in zip(measured[0], baseline[0], strict=True):
            self.assertEqual(frame, expected)
        self.assertEqual(measured[1], baseline[1])
        for actual, expected in zip(measured[2:], baseline[2:], strict=True):
            for key in ("score", "halfTime", "matchTimeMs", "physicsTick", "windowId"):
                self.assertEqual(actual[key], expected[key])
            for team, other in zip(actual["teams"], expected["teams"], strict=True):
                for key in ("slots", "used", "tactics"):
                    self.assertEqual(team[key], other[key])
                for p, q in zip(team["players"], other["players"], strict=True):
                    for key in ("squadIndex", "entered", "left", "playedMs", "fitness", "dismissed", "cards"):
                        self.assertEqual(p[key], q[key])

    def test_attack_across_snapshots(self):
        def in_flight(state):
            self.assertEqual(state["pendingPasser"], 28)

        def shot(state):
            self.assertEqual(state["physicsTick"], 8730)

        report = self.replay_checkpoints(fixture(28), {349740: in_flight, 1535400: shot})
        self.check_attacks(report)
        home, away = report["teams"]
        self.assertEqual(away["passContext"]["crosses"], dict(attempts=2, completed=1, unresolved=0))
        attacks = away["movement"]
        self.assertEqual([p["result"] for p in attacks["passes"] if p["cross"]],
                         ["OpponentControl", "Completed"])
        attempt = attacks["shotAttempts"][0]
        self.assertEqual((attempt["shooter"], attempt["result"], attempt["phaseIndex"]), (10, "Goal", 4))
        self.assertEqual(attempt["start"], dict(xMeters=-46.79, yMeters=11.938,
                                               matchMs=1535220, physicsTick=8730))
        loss = next(t for t in home["movement"]["turnovers"] if t["opponentPhase"] == 4)
        self.assertEqual((loss["shotsAgainst"], loss["goalAgainst"], loss["counterAttack"]), (1, True, False))
        self.assertTrue(loss["highRecovery"])

    def check_attacks(self, report):
        for side, team in enumerate(report["teams"]):
            data = team["movement"]
            phases = data["phases"]
            self.assertEqual(data["counterAttacks"], sum(p["counterAttack"] for p in phases))
            self.assertEqual(len(data["shotAttempts"]), team["shots"])
            counts = Counter(s["phaseIndex"] for s in data["shotAttempts"])
            for i, phase in enumerate(phases):
                self.assertEqual(counts[i], phase["shots"])
                self.assertLessEqual(phase["start"]["physicsTick"], phase["finish"]["physicsTick"])
                if phase["counterAttack"]:
                    self.assertTrue(phase["fromTurnover"])
            opponent = report["teams"][1-side]["movement"]["phases"]
            self.assertEqual([t["opponentPhase"] for t in data["turnovers"]],
                             [i for i, p in enumerate(opponent) if p["fromTurnover"]])
            for t in data["turnovers"]:
                p = opponent[t["opponentPhase"]]
                self.assertEqual((t["recovery"], t["shotsAgainst"], t["goalAgainst"], t["counterAttack"]),
                                 (p["start"], p["shots"], p["goal"], p["counterAttack"]))

    def test_take_on_without_tackle_animation(self):
        def crossing(state):
            self.assertEqual((state["physicsTick"], state["lastExclusive"], state["challenger"]),
                             (8238, 30, -1))

        report = self.replay_checkpoints(fixture(9), {1446840: crossing})
        players = {(p["side"], p["squadIndex"]): p["defense"] for p in report["players"]}
        self.assertEqual(players[1, 7]["takeOnsWon"], 1)
        self.assertEqual(players[0, 6]["dribbledPast"], 1)
        home, away = (team["defense"] for team in report["teams"])
        self.assertEqual((away["takeOnsWon"], home["dribbledPast"]), (1, 1))
        self.assertEqual((away["won"], home["lost"]), (0, 0))

    def test_defense_checkpoints(self):
        start = fixture(3)
        for team in start["teams"]:
            for i, slot in enumerate(team["formation"][1:6]):
                slot.update(x=7 + i, y=30 + 10 * i, role="CB", referenceX=(7 + i) / 50 - 1)

        def duel(state):
            self.assertEqual((state["challenger"], state["duelOpponent"]), (9, 24))

        def cut(state):
            self.assertEqual((state["pendingInterception"], state["pendingPasser"]), (29, 5))

        def clearing(state):
            self.assertEqual(state["pendingClearance"], 3)
            self.assertEqual(state["pendingPasser"], -1)

        report = self.replay_checkpoints(start, {1256220: duel, 1391400: cut, 4085460: clearing})
        home, away = (team["defense"] for team in report["teams"])
        self.assertEqual((home["interceptions"], home["clearances"], away["tackles"]), (1, 1, 0))
        self.assertEqual((home["lost"], away["won"], home["unresolved"]), (2, 2, 2))
        credited = [p for p in report["players"] if p["defense"]["clearances"]]
        self.assertEqual([(p["side"], p["squadIndex"]) for p in credited], [(0, 3)])

        # The emergency-command tag must not change physics or the AI's choices.
        control = self.game(dict(start, statistics=False))._env
        measured = self.game(start)._env
        for until in (2700000, 4085460, 4087260, 5400000):
            a = control.advance_manager(until, False)
            b = measured.advance_manager(until, False)
            self.assertEqual(worker.frame(control, a), worker.frame(measured, b))
            self.assertEqual(a["score"], b["score"])
            if until == 2700000:
                control.resume_manager(a["windowId"], [])
                measured.resume_manager(b["windowId"], [])

    def test_shot_location_and_multiple_defenders(self):
        for seed, index, inside, multiple in [(3, None, 0, 0), (25, 10, 1, 1)]:
            with self.subTest(seed=seed):
                native = self.game(fixture(seed))._env
                half = native.advance_manager(5400000, False)
                native.resume_manager(half["windowId"], [])
                native.advance_manager(5400000, False)
                report = native.manager_report()
                away = report["teams"][1]
                self.assertEqual(away["shots"], 1)
                self.assertEqual(away["shooting"]["insideBox"], inside)
                self.assertEqual(away["shooting"]["multiDefender"], multiple)
                if multiple:
                    shooter = next(p for p in report["players"] if p["side"] == 1 and p["squadIndex"] == index)
                    self.assertEqual(shooter["shooting"]["multiDefender"], 1)
                    self.assertEqual(shooter["shooting"]["unresolved"], 1)
                    self.assertEqual(report["teams"][0]["shooting"]["blocks"], 0)

    def test_shot_outcomes(self):
        for seed, side, key, expected in [(5, 0, "woodwork", 2), (6, 1, "blocks", 1)]:
            with self.subTest(seed=seed):
                native = self.game(fixture(seed))._env
                half = native.advance_manager(5400000, False)
                native.resume_manager(half["windowId"], [])
                native.advance_manager(5400000, False)
                teams = native.manager_report()["teams"]
                self.assertEqual(teams[side]["shooting"][key], expected)
                if key == "blocks":
                    self.assertEqual(teams[0]["shooting"]["blocked"], 1)

        # Pause on the release tick of each shot, before its outcome is known.
        def in_flight(count, tick):
            def check(state):
                self.assertEqual(state["physicsTick"], tick)
                self.assertEqual(state["teams"][1]["shots"], count)
            return check

        held = self.replay_checkpoints(fixture(27), {3617280: in_flight(1, 20316)})
        self.assertEqual(held["teams"][0]["shooting"]["held"], 1)
        self.assertEqual(held["teams"][1]["shooting"]["onTarget"], 1)
        report = self.replay_checkpoints(fixture(1), {395280: in_flight(1, 2396)})
        home, away = report["teams"]
        self.assertEqual(home["shooting"]["parried"], 1)
        self.assertEqual(away["shooting"]["onTarget"], 1)

    def check_movement(self, team, players):
        movement = team["movement"]
        direction = 1 if team["side"] == 0 else -1
        passes, turnovers = movement["passes"], movement["turnovers"]
        self.assertEqual(len(passes), team["passing"]["attempts"])
        self.assertEqual(len(turnovers), team["openPlayTurnovers"])
        pairs = Counter((p["passer"], p["receiver"]) for p in passes if p["result"] == "Completed")
        self.assertEqual(movement["network"], [
            dict(passer=a, receiver=b, completed=count) for (a, b), count in sorted(pairs.items())])
        self.assertEqual([(p["passer"], p["start"], p["finish"]) for p in passes
                          if p["result"] == "OpponentControl"],
                         [(t["lostBy"], t["loss"], t["recovery"]) for t in turnovers
                          if t["cause"] in ("Interception", "FailedPass")])
        for t in turnovers:
            self.assertEqual(t["highRecovery"], -direction * t["recovery"]["xMeters"] > 0)
            self.assertLessEqual(t["loss"]["physicsTick"], t["recovery"]["physicsTick"])
        for player in players:
            attempts = [p for p in passes if p["passer"] == player["squadIndex"]]
            self.assertEqual(len(attempts), player["passing"]["attempts"])
            counts = Counter()
            for p in attempts:
                a, b = p["start"], p["finish"]
                self.assertEqual(p["receiver"] is not None, p["result"] == "Completed")
                self.assertEqual(b is None, p["result"] in ("Out", "Offside", "Unresolved"))
                if p["result"] != "Completed":
                    continue
                x, y = direction * a["xMeters"], direction * b["xMeters"]
                counts["forward"] += y > x
                counts["progressive"] += round(y - x, 3) >= 10
                counts["finalThirdEntries"] += x < 55 / 3 <= y
                counts["boxEntries"] += (y >= 38.5 and abs(b["yMeters"]) <= 20.15 and
                                         (x < 38.5 or abs(a["yMeters"]) > 20.15))
            for key in ("forward", "progressive", "finalThirdEntries", "boxEntries"):
                self.assertEqual(player["passing"][key], counts[key])

    def check_spatial(self, report):
        crossings = report["goalCrossings"]
        self.assertEqual(report["coverage"]["goalCrossings"], "complete")
        self.assertEqual([sum(g["side"] == side for g in crossings) for side in range(2)],
                         list(report["score"]))
        self.assertEqual([(g["matchMs"], g["physicsTick"]) for g in crossings],
                         [(e[4], e[5]) for e in report["events"] if e[0] in ("Goal", "OwnGoal")])
        for g in crossings:
            self.assertLessEqual(abs(g["offsetMeters"]), 3.7)
            self.assertTrue(0 <= g["heightMeters"] <= 2.5)
            if "keeper" in g:
                self.assertTrue(any(p["side"] != g["side"] and p["squadIndex"] == g["keeper"]
                                    for p in report["players"]))
            if "nearestGapMeters" in g:
                self.assertGreaterEqual(g["nearestGapMeters"], 0)
                self.assertGreaterEqual(g["nearestHeightMeters"], 0)
        for side, team in enumerate(report["teams"]):
            players = [p for p in report["players"] if p["side"] == side]
            direction = 1 if side == 0 else -1
            self.assertEqual(sum(v["samples"] for v in team["shape"].values()) * 10,
                             report["openPlayMs"])
            for half, shape in team["shape"].items():
                self.assertGreater(shape["widthMeters"], 0)
                self.assertGreater(shape["depthMeters"], 0)
                self.assertEqual(shape["lineSamples"], shape["samples"])
                halves = [p["spatial"][half] for p in players]
                self.assertEqual(sum(h["samples"] for h in halves), 11 * shape["samples"])
                for h in halves:
                    run = h["running"]
                    self.assertEqual(len(h["heat"]), 60)
                    self.assertEqual(sum(h["heat"]), h["samples"])
                    self.assertEqual(h["meanXMeters"] is None, not h["samples"])
                    self.assertEqual(h["lastFatigue"] is None, not h["samples"])
                    self.assertLessEqual(h["carryMeters"], run["meters"])
                    self.assertLessEqual(run["meters"], h["samples"] * 0.15)
                    self.assertLessEqual(run["sprintMs"] + run["highMs"] + run["belowHighMs"],
                                         h["samples"] * 10)
                    self.assertLessEqual(run["peakMps"] or 0, 15)
            for row in [team, *players]:
                all_passes = team["movement"]["passes"]
                passes = [p for p in all_passes if p["passer"] == row.get("squadIndex", p["passer"])]
                groups = {key: [] for key in ("defensive", "middle", "attacking", "nearby", "crosses")}
                for attempt in passes:
                    x = direction * attempt["start"]["xMeters"]
                    groups["defensive" if x < -55/3 else "middle" if x < 55/3 else "attacking"].append(attempt)
                    if attempt["cross"]:
                        self.assertGreaterEqual(x, 55 / 3)
                        self.assertGreaterEqual(abs(attempt["start"]["yMeters"]), 20.15)
                        groups["crosses"].append(attempt)
                    if attempt["nearbyOpponent"]:
                        groups["nearby"].append(attempt)
                for key, group in groups.items():
                    counts = Counter(p["result"] for p in group)
                    self.assertEqual(row["passContext"][key], dict(
                        attempts=len(group), completed=counts["Completed"], unresolved=counts["Unresolved"]))

    def test_referee_report(self):
        metrics = {"Foul": "foulsCommitted", "Yellow": "yellowCards",
                   "Red": "straightReds", "Offside": "offsides"}
        for seed, expected in [(1, {"Shot"}), (13, {"Foul", "Yellow"}), (12, {"CornerAwarded"}),
                               (28, {"Shot"}), (3, {"Offside", "CornerAwarded"})]:
            with self.subTest(seed=seed):
                start = fixture(seed)
                half = worker.advance(dict(start=start, targetMs=5400000), self.path)
                final = worker.advance(dict(start=start, targetMs=5400000, snapshot=half["snapshot"],
                                            windowId=half["status"]["windowId"], changes=[]), self.path)
                report = final["report"]
                self.check_spatial(report)
                self.check_attacks(report)
                self.assertEqual((report["schemaVersion"], report["rulesVersion"]), (9, 11))
                events = half["events"] + final["events"]
                self.assertEqual(report["events"], events)
                self.assertTrue(expected.issubset({e[0] for e in events}))
                for key in (*metrics.values(), "dismissals", "cornersAwarded", "insideBox", "shotLocations"):
                    self.assertEqual(report["coverage"][key], "complete")
                self.assertGreater(report["openPlayMs"], 0)
                self.assertEqual(report["openPlayMs"], report["contestedMs"] +
                                 sum(t["controlledMs"] for t in report["teams"]))
                for key in ("counterAttacks", "crosses", "possessionPhases", "turnoverConsequences",
                            "aerialDuels", "takeOns", "multiDefender", "goalLineBlocks",
                            "passes", "shotsOnTarget", "saves", "blocks", "woodwork",
                            "tackles", "interceptions", "duels", "clearances",
                            "running", "positionHeat", "carries", "teamShape", "simulatedFatigue",
                            "passThirds", "nearbyOpponent",
                            "passNetwork", "passLocations", "progressivePasses", "turnoverLocations"):
                    self.assertEqual(report["coverage"][key], "partial")
                if seed == 1:
                    home, away = report["teams"]
                    self.assertEqual(home["defense"]["tackles"], 2)
                    self.assertEqual(away["defense"]["lost"], 2)
                    self.assertEqual(home["shooting"]["parried"], 1)
                if seed == 12:
                    self.assertEqual(report["teams"][1]["passing"]["unresolved"], 1)
                    self.assertEqual(report["teams"][1]["passContext"]["crosses"]["unresolved"], 1)
                if seed == 28:
                    home, away = report["teams"]
                    self.assertEqual(home["passContext"]["nearby"]["attempts"], 11)
                    self.assertEqual(home["passContext"]["middle"]["attempts"], 9)
                    self.assertEqual(away["shooting"]["onTarget"], 1)
                    self.assertGreater(away["passing"]["assists"], 0)
                    self.assertGreater(away["openPlayTurnovers"], 0)
                for side, team in enumerate(report["teams"]):
                    players = [p for p in report["players"] if p["side"] == side]
                    defense = team["defense"]
                    other = report["teams"][1 - side]
                    self.assertEqual(defense["takeOnsWon"], other["defense"]["dribbledPast"])
                    self.assertEqual(defense["aerialWon"], other["defense"]["aerialLost"])
                    self.assertEqual(defense["won"], other["defense"]["lost"])
                    self.assertEqual(defense["unresolved"], other["defense"]["unresolved"])
                    self.assertLessEqual(defense["interceptions"], other["passing"]["failed"])
                    for key in defense:
                        self.assertEqual(defense[key], sum(p["defense"][key] for p in players))
                    for p in players:
                        d = p["defense"]
                        self.assertLessEqual(d["tackles"], d["won"])
                        self.assertGreaterEqual(min(d["takeOnsWon"], d["dribbledPast"]), 0)
                    shooting = team["shooting"]
                    opponent = report["teams"][1 - side]["shooting"]
                    self.assertEqual(shooting["blocks"], opponent["blocked"])
                    self.assertLessEqual(shooting["held"] + shooting["parried"], opponent["onTarget"])
                    for key in shooting:
                        self.assertEqual(shooting[key], sum(p["shooting"][key] for p in players))
                    for p in players:
                        self.assertEqual(p["shots"], sum(p["shooting"][key] for key in
                                         ("onTarget", "offTarget", "blocked", "unresolved")))
                        shot = p["shooting"]
                        for key in ("woodwork", "multiDefender", "insideBox"):
                            self.assertLessEqual(shot[key], p["shots"])
                        self.assertLessEqual(shot["goalLineBlocks"], shot["blocks"])
                    causes = Counter(t["cause"] for t in team["movement"]["turnovers"])
                    self.assertEqual(causes["Interception"], other["defense"]["interceptions"])
                    self.assertEqual(causes["Tackle"], other["defense"]["tackles"])
                    self.check_movement(team, players)
                    passes = team["passing"]
                    self.assertGreater(passes["attempts"], 0)
                    self.assertGreater(passes["completed"], 0)
                    self.assertEqual(passes["attempts"], passes["completed"] + passes["failed"] + passes["unresolved"])
                    self.assertLessEqual(passes["keyPasses"], team["shots"])
                    self.assertLessEqual(passes["assists"], sum(p["goals"] for p in players))
                    for key in passes:
                        self.assertEqual(passes[key], sum(p["passing"][key] for p in players))
                    decisions = [e for e in events if e[1] == side]
                    self.assertEqual(team["cornersAwarded"], sum(e[0] == "CornerAwarded" for e in decisions))
                    for p in players:
                        actor = p["squadIndex"]
                        status = final["status"]["teams"][side]["players"][actor]
                        self.assertEqual(p["discipline"]["dismissals"], int(status["dismissed"]))
                        for kind, key in metrics.items():
                            self.assertEqual(p["discipline"][key],
                                             sum(e[0] == kind and e[2] == actor for e in decisions))
                    for key in (*metrics.values(), "dismissals"):
                        self.assertEqual(team["discipline"][key], sum(p["discipline"][key] for p in players))

    def test_snapshot_guard(self):
        start = fixture()
        result = worker.advance(dict(start=start, targetMs=9000), self.path)
        saved = result["snapshot"]
        for key, value in [("build", "old"), ("version", 2), ("key", "other")]:
            with self.assertRaises(ValueError):
                worker.advance(dict(start=start, targetMs=10000, snapshot={**saved, key: value}), self.path)

    def test_restore(self):
        start = fixture()
        g = self.game(start)
        n = g._env
        restart = n.advance_manager(5400000, True)
        slots = list(range(11))
        slots[8] = 11
        tactics = dict(defenseWidth=.8, offenseDepth=.4)
        n.resume_manager(restart["windowId"], [dict(side=0, slots=slots, tactics=tactics)])
        before = n.advance_manager(1500000, False)
        saved = g.get_state({})
        expected = n.advance_manager(1650000, False)
        picture = worker.frame(n, expected)
        h = self.game(start)
        h.set_state(saved)
        self.assertEqual(h._env.manager_status(False), before)
        actual = h._env.advance_manager(1650000, False)
        self.assertEqual(actual, expected)
        self.assertEqual(worker.frame(h._env, actual), picture)

    def run_worker(self, request):
        src, dst = self.path / "in.json", self.path / "out.json"
        src.write_text(json.dumps(request))
        subprocess.run([sys.executable, "-B", worker.__file__, str(src), str(dst)],
                       stdout=subprocess.PIPE, check=True, timeout=120)
        return json.loads(dst.read_text())

    def replay_checkpoints(self, start, checks):
        # The control match never saves or restores. The other match changes
        # worker process at the checkpoint and at each half-time boundary.
        control = self.game(start)._env
        request = dict(start=start)
        events = []
        for until in sorted([*checks, 2700000, 5400000]):
            expected = control.advance_manager(until, False)
            actual = self.run_worker(dict(request, targetMs=until))
            self.assertEqual(actual["status"], json.loads(json.dumps(expected)))
            events.extend(actual["events"])
            request = dict(start=start, snapshot=actual["snapshot"])
            if until in checks:
                before = control.manager_status(True)
                checks[until](before)
                restored = self.game(start)
                restored.set_state(base64.b64decode(actual["snapshot"]["state"], validate=True))
                self.assertEqual(restored._env.manager_status(True), before)
                self.assertEqual(worker.frame(restored._env, before), worker.frame(control, before))
            if until == 2700000:
                control.resume_manager(expected["windowId"], [])
                request.update(windowId=expected["windowId"], changes=[])
        self.assertEqual(events, json.loads(json.dumps(control.take_manager_events())))
        self.assertEqual(actual["report"], json.loads(json.dumps(control.manager_report())))
        return actual["report"]

    def test_control_confirmation_and_throw_in(self):
        start = fixture(10)
        live, loaded = self.game(start), self.game(start)
        live._env.advance_manager(70380, False)
        before = live._env.manager_status(True)
        self.assertGreaterEqual(before["pendingPasser"], 0)
        self.assertGreaterEqual(before["lastExclusive"], 0)
        loaded.set_state(live.get_state({}))
        for game in (live, loaded):
            game._env.advance_manager(70560, False)
            after = game._env.manager_status(True)
            self.assertEqual(after["physicsTick"], before["physicsTick"] + 1)
            self.assertEqual(after["pendingPasser"], -1)
            self.assertEqual(after["lastExclusive"], before["lastExclusive"])
        self.assertTrue(live.get_state({}) == loaded.get_state({}))

        # A throw-in taker is also a ball retainer. The outgoing pass must
        # already be closed before restart preparation attaches the ball.
        live._env.advance_manager(2631420, False)
        self.assertEqual(live._env.manager_status(True)["pendingPasser"], 24)
        window = live._env.advance_manager(2631600, True)
        self.assertEqual((window["reason"], window["restart"]), ("Restart", 5))
        self.assertEqual(live._env.manager_status(True)["pendingPasser"], -1)
        live._env.resume_manager(window["windowId"], [])
        live._env.advance_manager(2631600, False)
        throw = live._env.manager_status(True)
        self.assertTrue(throw["retained"])
        self.assertEqual(throw["lastExclusive"], -1)

    def test_keeper_control(self):
        start = self.advantage_fixture(5)
        live, restored = self.game(start), self.game(start)
        live._env.advance_manager(523620, False)
        before = live._env.manager_status(True)
        self.assertFalse(before["retained"])
        self.assertGreater(before["looseTicks"], 0)
        restored.set_state(live.get_state({}))
        for game in (live, restored):
            step = game._env.advance_manager(523800, True)
            self.assertEqual(step["reason"], "TargetReached")
            self.assertEqual(step["physicsTick"], before["physicsTick"] + 1)
            after = game._env.manager_status(True)
            info = game._env.get_info()
            self.assertEqual((info.ball_owned_team, info.ball_owned_player), (1, 0))
            self.assertTrue(after["retained"])
            self.assertEqual(after["looseTicks"], 0)
        self.assertTrue(live.get_state({}) == restored.get_state({}))

    def test_movement_coordinates(self):
        # At release the action timestamp precedes the clock increment.
        # Control is sampled after the step. The public observation uses
        # field scales from defines.hpp and the last committed position.
        native = self.game(fixture(7))._env
        samples = []
        for target in (59940, 82080, 1175400):
            state = native.advance_manager(target, False)
            info = native.get_info()
            samples.append((state["physicsTick"], info.ball_position[0] * 54.4,
                            info.ball_position[1] * -83.6))
        half = native.advance_manager(5400000, False)
        native.resume_manager(half["windowId"], [])
        native.advance_manager(5400000, False)
        home, away = (t["movement"]["passes"][0] for t in native.manager_report()["teams"])
        for row, (tick, x, y) in zip((away["start"], away["finish"], home["start"]), samples, strict=True):
            self.assertEqual(row["physicsTick"], tick)
            self.assertAlmostEqual(row["xMeters"], x, delta=0.00051)
            self.assertAlmostEqual(row["yMeters"], y, delta=0.00051)

    def test_contested_pass_and_offside(self):
        def contested(state):
            self.assertTrue(state["disputed"])
            self.assertEqual((state["pendingPasser"], state["lastExclusive"]), (25, -1))

        def receiving(state):
            self.assertFalse(state["disputed"])
            self.assertEqual((state["pendingPasser"], state["lastExclusive"]), (25, 31))

        def confirmed(state):
            self.assertEqual((state["pendingPasser"], state["lastExclusive"]), (-1, 31))

        def in_flight(state):
            self.assertEqual(state["pendingPasser"], 10)
            self.assertGreater(state["physicsTick"], state["releaseTick"])
            self.assertGreater(state["looseTicks"], 0)

        report = self.replay_checkpoints(fixture(7), {
            385380: contested, 390060: receiving, 390240: confirmed, 1278360: in_flight
        })
        offsides = [e for e in report["events"] if e[0] == "Offside"]
        self.assertEqual([e[1:3] for e in offsides], [[0, 9]])
        self.assertEqual(offsides[0][4], 1278900)
        movement = report["teams"][0]["movement"]
        self.assertEqual(len(movement["network"]), 10)
        self.assertEqual([p["passer"] for p in movement["passes"] if p["result"] == "Offside"], [10])
        passing = report["teams"][0]["passing"]
        self.assertEqual((passing["forward"], passing["progressive"]), (8, 2))
        self.assertEqual((passing["completed"], passing["failed"], passing["unresolved"]), (11, 4, 1))
        home = {p["squadIndex"]: p["passing"] for p in report["players"] if p["side"] == 0}
        self.assertEqual((home[10]["completed"], home[10]["failed"]), (1, 1))
        self.assertEqual((home[5]["failed"], home[5]["unresolved"]), (1, 0))

    @staticmethod
    def advantage_fixture(seed):
        # Low balance makes a standing tackle cause a fall in these fixtures.
        start = fixture(seed)
        for team in start["teams"]:
            for player in team["squad"]:
                player["physical_balance"] = .05
        return start

    def test_reversed_prediction_history(self):
        # An immediate round trip used to match byte for byte while the
        # restored AI looked at a mirrored prediction on the next tick.
        start = self.advantage_fixture(5)
        original = self.game(start)
        self.assertTrue(original._env.config.reverse_team_processing)
        original._env.advance_manager(528120, False)
        restored = self.game(start)
        restored.set_state(original.get_state({}))
        for game in (original, restored):
            self.assertEqual(game._env.advance_manager(528300, False)["physicsTick"], 3135)
        self.assertTrue(original.get_state({}) == restored.get_state({}),
                        "Native match states diverged one tick after loading")

    def test_pending_advantage(self):
        def waiting(state):
            self.assertTrue(state["pendingAdvantage"])

        # Seed 7 recalls play for a foul. Seed 8 plays on without a whistle.
        for seed, target, expected in [(7, 3409200, [[1, 6, 4, 3443760]]), (8, 2417400, [])]:
            with self.subTest(seed=seed):
                report = self.replay_checkpoints(self.advantage_fixture(seed), {target: waiting})
                self.assertEqual([e[1:5] for e in report["events"] if e[0] == "Foul"], expected)
                self.assertEqual(sum(t["discipline"]["foulsCommitted"] for t in report["teams"]),
                                 len(expected))

    def test_full_match(self):
        start = fixture()
        a = self.run_worker(dict(start=start, targetMs=5400000, stopAtRestart=True))
        self.assertEqual(a["status"]["reason"], "Restart")
        slots = list(range(11))
        slots[8] = 11
        change = dict(side=0, slots=slots)
        b = self.run_worker(dict(start=start, snapshot=a["snapshot"], targetMs=5400000,
                                 windowId=a["status"]["windowId"], changes=[change]))
        self.assertEqual(b["status"]["phase"], "HalfTime")
        slots[8] = 12
        slots[1], slots[2] = slots[2], slots[1]
        c = self.run_worker(dict(start=start, snapshot=b["snapshot"], targetMs=5400000,
                                 windowId=b["status"]["windowId"], changes=[change]))
        self.check_spatial(c["report"])
        spaces = {p["squadIndex"]: p["spatial"] for p in c["report"]["players"] if p["side"] == 0}
        self.assertEqual(spaces[12]["firstHalf"]["samples"], 0)
        self.assertEqual(spaces[11]["secondHalf"]["samples"], 0)
        self.assertEqual(spaces[8]["secondHalf"]["running"]["meters"], 0)
        self.assertGreater(spaces[12]["secondHalf"]["running"]["meters"], 0)
        self.assertIsNone(c["snapshot"])
        self.assertEqual(c["frames"], [])
        final = c["status"]
        self.assertEqual((final["phase"], final["matchTimeMs"]), ("FullTime", 5400000))
        home = final["teams"][0]
        self.assertEqual((home["used"], home["slots"]), (2, slots))
        self.assertEqual(sum(home["players"][i]["playedMs"] for i in [8, 11, 12]), 5400000)
        events = a["events"] + b["events"] + c["events"]
        self.assertIsNone(b["report"])
        self.assertTrue(any(event[0] == "Shot" for event in events))
        self.assertEqual([e[0] for e in events if e[1] < 0], ["HalfTime", "FullTime"])
        self.assertEqual(b["events"][-1][0:5], ["HalfTime", -1, -1, -1, 2700000])
        self.assertEqual(c["events"][-1][0:5], ["FullTime", -1, -1, -1, 5400000])
        self.assertEqual(c["report"]["events"], events)
        self.assertEqual([e[-1] for e in events], list(range(len(events))))
        self.assertEqual(len(c["report"]["players"]), 24)
        self.assertEqual(c["report"]["score"], final["score"])
        for side, team in enumerate(final["teams"]):
            goals = sum(p.get("goals", 0) for p in team["players"])
            self.assertEqual(goals + team["ownGoalsFor"] + team["uncreditedGoals"],
                             final["score"][side])
            self.assertEqual(team["shots"], sum(p.get("shots", 0) for p in team["players"]))
            self.assertEqual(team["shots"], sum(e[0] == "Shot" and e[1] == side for e in events))
        # Same decisions in one process with a denser observation schedule.
        native = self.game(start)._env
        first = native.advance_manager(5400000, True)
        slots[8] = 11
        slots[1], slots[2] = slots[2], slots[1]
        native.resume_manager(first["windowId"], [change])
        for ms in range(1200000, 2700000, 100000):
            state = native.advance_manager(ms, False)
            worker.frame(native, state)
        half = native.advance_manager(5400000, False)
        slots[8] = 12
        slots[1], slots[2] = slots[2], slots[1]
        native.resume_manager(half["windowId"], [change])
        result = native.advance_manager(5400000, False)
        self.assertEqual(json.loads(json.dumps(result)), final)
        self.assertEqual(json.loads(json.dumps(native.take_manager_events())), events)
        self.assertEqual(json.loads(json.dumps(native.manager_report())), c["report"])
        self.assertEqual(native.manager_report(), native.manager_report())
        self.assertEqual(native.advance_manager(5400000, False), result)
