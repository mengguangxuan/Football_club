"""Advance one segment of a match with the Google Research Football engine."""

import base64
import json
import sys
import types
from pathlib import Path

from gfootball.env import config, football_env_core
from gfootball_engine import e_GameMode, e_PlayerRole, e_Team


GAME_STEPS = 3000
MATCH_SECONDS = 90 * 60
SCENARIO = "gfootball.scenarios.touchline_match"


def build_scenario(request):
    scenario = types.ModuleType(SCENARIO)

    def configure(builder):
        settings = builder.config()
        settings.game_duration = GAME_STEPS
        settings.second_half = GAME_STEPS // 2
        settings.deterministic = False
        settings.left_team_difficulty = 0.7
        settings.right_team_difficulty = 0.7
        for team, slots in zip((e_Team.e_Left, e_Team.e_Right), request["teams"], strict=True):
            builder.SetTeam(team)
            for slot in slots:
                role = getattr(e_PlayerRole, "e_PlayerRole_" + slot["role"])
                builder.AddPlayer(slot["x"] / 50 - 1, (slot["y"] / 50 - 1) * 0.42, role)

    scenario.build_scenario = configure
    sys.modules[SCENARIO] = scenario


def pitch_point(position):
    return {"x": round((float(position[0]) + 1) * 50, 4),
            "y": round((float(position[1]) / 0.42 + 1) * 50, 4)}


RESTARTS = {
    int(e_GameMode.e_GameMode_KickOff): "Kickoff",
    int(e_GameMode.e_GameMode_GoalKick): "GoalKick",
    int(e_GameMode.e_GameMode_FreeKick): "FreeKick",
    int(e_GameMode.e_GameMode_Corner): "Corner",
    int(e_GameMode.e_GameMode_ThrowIn): "ThrowIn",
    int(e_GameMode.e_GameMode_Penalty): "Penalty",
}


def displacement(direction):
    # Horizontal units match pitch_point, per engine step. No origin translation.
    return {"dx": round(float(direction[0]) * 50, 6),
            "dy": round(float(direction[1]) / 0.42 * 50, 6)}


def control_reading(observation):
    mode = observation["game_mode"]
    return {
        "ownerSide": int(observation["ball_owned_team"]),
        "ownerSlot": int(observation["ball_owned_player"]),
        "phase": ({"OpenPlay": {}} if mode == int(e_GameMode.e_GameMode_Normal)
                  else {"Preparing": {"kind": RESTARTS[mode]}}),
    }


def possession_change(owner, reading, scored):
    if scored or "OpenPlay" not in reading["phase"]:
        return -1, False
    side = reading["ownerSide"]
    if side == -1:
        return owner, False
    return side, owner != -1 and owner != side


def frame(observation, second, intermediate=()):
    direction = observation["ball_direction"]
    return {
        "second": second,
        "step": GAME_STEPS - observation["steps_left"],
        "ball": {"position": pitch_point(observation["ball"]),
                 "height": float(observation["ball"][2]),
                 "displacement": displacement(direction),
                 "verticalDisplacement": float(direction[2])},
        **control_reading(observation),
        "intermediate": intermediate,
        "teams": [[{"point": pitch_point(point), "movement": displacement(motion)}
                   for point, motion in zip(observation[key], observation[key + "_direction"], strict=True)]
                  for key in ("left_team", "right_team")],
    }


def step_events(facts, second, step, score, next_score):
    remaining = [after - before for before, after in zip(score, next_score, strict=True)]
    for kind, side, player, other, touch, x, y in facts:
        if kind in ("Goal", "OwnGoal"):
            # The score belongs to the beneficiary, even for an own goal.
            if kind == "OwnGoal":
                side = 1 - side
            if remaining[side] <= 0:
                raise ValueError("GRF goal credit disagrees with score")
            remaining[side] -= 1
        yield {"kind": kind, "second": second, "step": step, "side": side, "player": player,
               "other": other if other >= 0 else None, "touch": touch, "point": pitch_point((x, y))}
    for side, count in enumerate(remaining):
        for _ in range(count):
            yield {"kind": "Goal", "second": second, "step": step, "side": side, "player": None}


def confirmed_events(events):
    # GRF keeps one pending foul. Preserve its original place among contacts
    # only when the referee subsequently confirms it in this segment.
    pending = None
    for event in events:
        if event["kind"] == "FoulCandidate":
            pending = event
        elif event["kind"] == "AdvantagePlayed":
            pending = None
        elif event["kind"] == "Foul":
            if pending and all(pending[key] == event[key] for key in ("side", "player", "other")):
                pending["kind"] = "Foul"
                event["kind"] = "FoulDecision"
            pending = None
    return [e for e in events if e["kind"] not in ("FoulCandidate", "FoulDecision")]


def advance(request, traces_dir):
    build_scenario(request)
    settings = config.Config({
        "level": SCENARIO.rsplit(".", 1)[1],
        "players": [],
        "game_engine_random_seed": request["seed"],
        "tracesdir": str(traces_dir),
    })
    engine = football_env_core.FootballEnvCore(settings)
    try:
        previous = request["snapshot"]
        saved = engine.set_state(base64.b64decode(previous, validate=True)) if previous else {}
        observation = engine.observation()
        take_facts = getattr(engine._env, "take_facts", None)
        take_shots = None if take_facts else getattr(engine._env, "take_shots", None)
        if take_facts:
            take_facts()
        elif take_shots is not None:
            take_shots()
        start = request["startSecond"]
        end = request["endSecond"]
        if start and (not previous or GAME_STEPS - observation["steps_left"] != start * GAME_STEPS // MATCH_SECONDS):
            raise ValueError("The saved engine state does not match the start of the segment")
        frames = [frame(observation, 0)] if start == 0 else []
        events = []
        owner = -1 if start in (0, MATCH_SECONDS // 2) else saved.get("last_owner", -1)
        score = observation["score"]
        done = False
        for second in range(start + 5, end + 1, 5):
            target_step = second * GAME_STEPS // MATCH_SECONDS
            intermediate = []
            while GAME_STEPS - observation["steps_left"] < target_step:
                if done:
                    raise ValueError("GRF ended the match before the segment boundary")
                observation, _, done, _ = engine.step(())
                step = GAME_STEPS - observation["steps_left"]
                if take_shots is not None:
                    events.extend({"kind": "Shot", "second": second, "step": step, "side": side, "player": player}
                                  for side, player in take_shots())
                next_score = observation["score"]
                events.extend(step_events(take_facts() if take_facts else (), second, step, score, next_score))
                reading = control_reading(observation)
                if step < target_step:
                    intermediate.append(reading)
                owner, changed = possession_change(owner, reading, next_score != score)
                if changed:
                    events.append({"kind": "Recovery", "second": second, "step": step, "side": owner,
                                   "player": reading["ownerSlot"]})
                score = next_score
            frames.append(frame(observation, second, intermediate))
        snapshot = None if end == MATCH_SECONDS else base64.b64encode(
            engine.get_state({"last_owner": owner})).decode("ascii")
        return {"score": {"homeGoals": score[0], "awayGoals": score[1]},
                "snapshot": snapshot, "frames": frames, "events": confirmed_events(events),
                "tracksShots": take_facts is not None or take_shots is not None,
                "tracksContacts": take_facts is not None}
    finally:
        engine.close()


if __name__ == "__main__":
    request_path, result_path = map(Path, sys.argv[1:])
    request = json.loads(request_path.read_text(encoding="utf-8"))
    result = advance(request, result_path.parent / "traces")
    result_path.write_text(json.dumps(result, allow_nan=False, separators=(",", ":")), encoding="utf-8")
