"""Transport for native manager matches. Snapshots are private server data."""
import base64
import hashlib
import json
import sys
import types
from pathlib import Path

import gfootball_engine
from gfootball.env import config, football_env_core
from gfootball_engine import e_PlayerRole, e_Team

LEVEL = "gfootball.scenarios.manager_match"
VERSION = 12
PROTOCOL = 15
BUILD = Path(gfootball_engine.__file__).with_name("manager-build-id").read_text().strip()


def unique_object(pairs):
    result = dict(pairs)
    if len(result) != len(pairs):
        raise ValueError("duplicate JSON key")
    return result


def identity(start):
    payload = json.dumps(start, sort_keys=True, allow_nan=False, separators=(",", ":"))
    return hashlib.sha256(payload.encode()).hexdigest()


def position(slot):
    x, y = slot["x"], slot["y"]
    if not (0 <= x <= 100 and 0 <= y <= 100):
        raise ValueError("position outside pitch")
    role = getattr(e_PlayerRole, "e_PlayerRole_" + slot["role"])
    return dict(x=x / 50 - 1, y=(y / 50 - 1) * 0.42, role=role)


def create(start, traces):
    if start.get("protocol") != PROTOCOL:
        raise ValueError("incompatible manager protocol")
    key = identity(start)
    scenario = types.ModuleType(LEVEL)

    def configure(builder):
        settings = builder.config()
        settings.game_duration = 3000
        settings.second_half = 1500
        settings.deterministic = False
        settings.left_team_difficulty = settings.right_team_difficulty = 0.7
        for side, team in zip((e_Team.e_Left, e_Team.e_Right), start["teams"], strict=True):
            builder.SetTeam(side)
            for slot in team["formation"]:
                builder.AddPlayer(**position(slot))
        settings.set_squads(start["teams"][0]["squad"], start["teams"][1]["squad"],
                            key, start.get("statistics", True),
                            start["teams"][0]["tactics"], start["teams"][1]["tactics"],
                            start.get("durationFactor", 30 / 90),
                            [[slot["referenceX"] for slot in team["formation"]]
                             for team in start["teams"]],
                            [t["directives"] for t in start["teams"]],
                            [[p["lane"] for p in t["formation"]] for t in start["teams"]])

    scenario.build_scenario = configure
    sys.modules[LEVEL] = scenario
    settings = config.Config({"level": LEVEL.rsplit(".", 1)[1], "players": [],
                              "game_engine_random_seed": start["seed"],
                              "tracesdir": str(traces)})
    return football_env_core.FootballEnvCore(settings)


def change_request(change):
    result = dict(change)
    if "formation" in change:
        result["formation"] = []
        for slot in change["formation"]:
            point = position(slot)
            result["formation"].append(dict(point, role=int(point["role"]),
                                            referenceX=slot["referenceX"], lane=slot["lane"]))
    return result


def frame(native, state):
    info = native.get_info()
    teams = []
    for players, team in zip((info.left_team, info.right_team), state["teams"], strict=True):
        teams.append([dict(id=i, x=p.position[0], y=p.position[1])
                      for p, i in zip(players, team["slots"], strict=True) if i >= 0])
    return dict(ms=state["matchTimeMs"], tick=state["physicsTick"],
                ball=[info.ball_position[i] for i in range(3)], teams=teams)


def verify_plans(state, expected):
    for actual, plan in zip(state["teams"], expected, strict=True):
        if any(actual[key] != plan[key] for key in ("directives", "lanes", "slots")):
            raise ValueError("GRF directive or lineup mismatch")
        if (actual["tactics"].keys() != plan["tactics"].keys() or
                any(abs(v - plan["tactics"][k]) > 1e-6 for k, v in actual["tactics"].items())):
            raise ValueError("GRF tactic mismatch")


def advance(request, traces):
    start = request["start"]
    key = identity(start)
    saved = request.get("snapshot")
    if saved and (saved["version"] != VERSION or saved["key"] != key or saved["build"] != BUILD):
        raise ValueError("incompatible match snapshot")
    game = create(start, traces)
    try:
        native = game._env
        if saved:
            game.set_state(base64.b64decode(saved["state"], validate=True))
        state = native.manager_status(False)
        if state.get("protocol") != PROTOCOL:
            raise ValueError("incompatible GRF manager build")
        if saved:
            expected = [dict(t) for t in request["expectedBefore"]]
            verify_plans(state, expected)
        else:
            expected = [dict(t, slots=list(range(11)), lanes=[p["lane"] for p in t["formation"]])
                        for t in start["teams"]]
            verify_plans(state, expected)
        trace = request.get("trace")
        if trace is not None:
            native.trace_manager(trace["side"], trace.get("squadIndex", -1), trace["start"], trace["end"])
        frames = []
        interval = request.get("sampleMs", 0)
        if type(interval) is not int or (interval != 0 and interval < 1000):
            raise ValueError("invalid sampling interval")
        if interval and not saved:
            # Let the referee place both sides before recording the zero frame.
            state = native.advance_manager(0, False)
            frames.append(frame(native, state))
        confirmed = None
        if "windowId" in request:
            changes = [change_request(change) for change in request["changes"]]
            previous_ms = state["matchTimeMs"]
            state = native.resume_manager(request["windowId"], changes)
            if state["confirmedMs"] != previous_ms:
                raise ValueError("GRF confirmation time mismatch")
            confirmed = state["confirmedMs"]
            for change in changes:
                plan = expected[change["side"]]
                plan.update(change)
                if "formation" in change:
                    plan["lanes"] = [p["lane"] for p in change["formation"]]
            verify_plans(state, expected)
            if interval:
                frames.append(frame(native, state))
        elif request.get("changes"):
            raise ValueError("changes require a window")
        target = request["targetMs"]
        if type(target) is not int or not state["matchTimeMs"] <= target <= 5400000:
            raise ValueError("invalid target")
        stop = request.get("stopAtRestart", False)
        while True:
            now = state["matchTimeMs"]
            until = min(target, (now // interval + 1) * interval) if interval else target
            state = native.advance_manager(until, stop)
            if interval and (not frames or frames[-1]["tick"] != state["physicsTick"]):
                frames.append(frame(native, state))
            if state["reason"] != "TargetReached" or state["matchTimeMs"] >= target:
                break
        events = list(native.take_manager_events())
        snapshot = None
        report = None
        if state["phase"] != "FullTime":
            snapshot = dict(version=VERSION, build=BUILD, key=key,
                            state=base64.b64encode(game.get_state({})).decode("ascii"))
        elif start.get("statistics", True):
            report = native.manager_report()
        result = dict(status=state, events=events, frames=frames, snapshot=snapshot,
                      report=report, build=BUILD, confirmedMs=confirmed)
        if trace is not None:
            result["trace"] = native.manager_trace()
        return result
    finally:
        game.close()


if __name__ == "__main__":
    src, dst = map(Path, sys.argv[1:])
    request = json.loads(src.read_text(encoding="utf-8"), object_pairs_hook=unique_object)
    response = advance(request, dst.parent / "traces")
    dst.write_text(json.dumps(response, allow_nan=False, separators=(",", ":")), encoding="utf-8")
