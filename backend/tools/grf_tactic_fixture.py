"""Shared team and tactic inputs for fixed-seed manager tests."""
from pathlib import Path
import re

import grf_manager as worker


def instructions(**changes):
    defaults = dict(defenseWidth=.70, offenseDepth=.34, offenseWidth=.74, defenseDepth=.30,
                    offenseOwnHalf=.50, defenseOwnHalf=.50,
                    offenseMidfieldFocus=.88, defenseMidfieldFocus=.96,
                    offenseMidfieldFocusStrength=.50, defenseMidfieldFocusStrength=.50,
                    offenseSideFocusStrength=.88, defenseSideFocusStrength=.16,
                    offenseMicroFocusStrength=.92, defenseMicroFocusStrength=.96,
                    dribbleCenterMagnet=.72, dribbleOffensiveness=.50)
    return {**defaults, **changes}


def fixture(seed=42, bench=2):
    source = Path(__file__).resolve().parents[1] / "football/third_party/gfootball_engine/src/utils.hpp"
    enum = source.read_text().split("enum PlayerStat {")[1].split("player_stat_max")[0]
    keys = re.findall(r"\b\w+_\w+\b", enum)
    assert len(set(keys)) == 22
    positions = [(3, 50, "GK"), (21, 13, "LB"), (18, 36, "CB"), (18, 64, "CB"),
                 (21, 87, "RB"), (29, 50, "DM"), (36, 35, "CM"), (36, 65, "CM"),
                 (43, 12, "LM"), (43, 88, "RM"), (49, 50, "CF")]
    # Pin the reference coordinates of the historical event replay fixtures.
    formation = [dict(x=x, y=y, role=role, referenceX=x / 50 - 1,
                      lane='Left' if y*3 < 100 else 'Right' if y*3 > 200 else 'Centre') for x, y, role in positions]
    teams = []
    for side, n in enumerate((11 + bench, 11)):
        squad = [{key: round(.55 + side * .04 + i * .01 + k * .002, 3)
                  for k, key in reversed(list(enumerate(keys)))} for i in range(n)]
        teams.append(dict(formation=[slot.copy() for slot in formation], squad=squad,
                          tactics=instructions(), directives=dict(rules=[], limits=[])))
    # Preserve fixed event checkpoints at the original GRF clock scale.
    return dict(protocol=worker.PROTOCOL, seed=seed, match="test", teams=teams, durationFactor=.0554)


def expanded_fixture(seed=42):
    start = fixture(seed)
    for team in start["teams"]:
        for slot in team["formation"][1:]:
            slot["referenceX"] = (slot["x"] - 33.5) / 16
    return start
