"""One isolated, bounded open-play exercise. No snapshots or match writes."""
import json
import math
import sys
from pathlib import Path

import grf_manager as manager


def place(teams, owner, holder):
    if (owner not in (0, 1) or not 0 <= holder < 11 or len(teams) != 2 or
            any(len(line) != 11 for line in teams)):
        raise ValueError("invalid practice lineup")
    ball = teams[owner][holder]["point"]

    def spot(row, side, index):
        p = row["point"]
        motion = row.get("velocity")
        on_ball = (side, index) == (owner, holder)
        dx = (100 * (1-side) if on_ball else ball["x"]) - p["x"]
        dy = (50 if on_ball else ball["y"]) - p["y"]
        dx *= 1.1
        dy *= .72
        speed = 0
        if motion:
            speed = math.hypot(motion["x"], motion["y"])
            if speed >= .5:
                dx, dy = motion["x"], motion["y"]
            else:
                speed = 0
        length = math.hypot(dx, dy) or 1
        return dict(x=p["x"], y=p["y"], dx=dx/length, dy=dy/length,
                    speed=min(speed, 4 if on_ball else 8))

    return [[spot(p, side, i) for i, p in enumerate(line)] for side, line in enumerate(teams)]


def point(p):
    # GRF shared-info scales and the actual 110 x 72 m pitch differ.
    return dict(x=round(50 + p[0]*54.4/1.1, 4), y=round(50 + p[1]*83.6/.72, 4))


def simulate(request, traces):
    start = request["start"]
    if start["statistics"] is not False:
        raise ValueError("practice must disable official statistics")
    game = manager.create(dict(start, durationFactor=1/3), traces)
    try:
        native = game._env
        side, slot = request["owner"], request["holder"]
        spots = place(request["spots"], side, slot)
        state = native.start_rehearsal(spots, side, slot, request["age"], request["difference"])
        zero = state["physicsTick"]
        native.trace_manager(0, -1, zero, zero+800)
        frames = []
        outcome = "Time"
        for _ in range(82):
            tick = state["physicsTick"] - zero
            info = native.get_info()
            frames.append(dict(ms=tick*10, players=[point(p.position) for p in info.left_team],
                               opponents=[point(p.position) for p in info.right_team],
                               ball=point(info.ball_position), height=round(info.ball_position[2], 3),
                               owner=info.ball_owned_team, holder=info.ball_owned_player))
            if state["score"][0]-state["score"][1] != request["difference"]:
                outcome = "Goal"
                break
            if not info.is_in_play or state["windowId"]:
                outcome = "Stoppage"
                break
            if tick >= 800:
                break
            # 30 ms on the match clock per 10 ms physics step at durationFactor 1/3.
            state = native.advance_manager(state["matchTimeMs"] + 300, True)

        decisions = []
        seen = set()
        for row in native.manager_trace()["rows"]:
            stage = row["stage"]
            if stage not in ("Started", "PassTouch", "ShotOrClearance", "PassScore", "PassThreshold"):
                continue
            key = (row["squadIndex"], stage, row.get("action"))
            if stage in ("PassScore", "PassThreshold") and (key in seen or row["before"] == row["after"]):
                continue
            seen.add(key)
            decisions.append(dict(ms=(row["tick"]-zero)*10, player=row["squadIndex"],
                                  stage=stage, action=row.get("action")))
        return dict(frames=frames, decisions=decisions, outcome=outcome)
    finally:
        game.close()


if __name__ == "__main__":
    src, dst = map(Path, sys.argv[1:])
    request = json.loads(src.read_text(encoding="utf-8"), object_pairs_hook=manager.unique_object)
    result = simulate(request, dst.parent / "traces")
    dst.write_text(json.dumps(result, allow_nan=False, separators=(",", ":")), encoding="utf-8")
