"""Combine downloaded squads, a dated league table, and openfootball's future fixtures."""

import argparse
from collections import Counter
import csv
from datetime import datetime, timezone
import json
from pathlib import Path
from zoneinfo import ZoneInfo


POSITIONS = {
    "Goalkeeper": ("Goalkeeper",),
    "Defender": ("CentreBack", "FullBack"),
    "Midfielder": ("CentralMidfield", "DefensiveMidfield", "AttackingMidfield"),
    "Attacker": ("Striker", "Winger"),
}
# Position templates for new games, not real player measurements.
# Columns are goalkeeper, defender, midfielder and attacker.
RATINGS = {
    "physical_balance": (0.941, 0.902, 0.803, 0.631),
    "physical_reaction": (1.000, 0.857, 0.813, 0.796),
    "physical_acceleration": (0.796, 0.734, 0.814, 0.997),
    "physical_velocity": (0.652, 0.734, 0.814, 0.997),
    "physical_stamina": (0.796, 0.686, 0.736, 0.796),
    "physical_agility": (0.941, 0.703, 0.863, 1.000),
    "physical_shotpower": (0.941, 0.839, 0.940, 1.000),
    "technical_standingtackle": (0.362, 0.901, 0.647, 0.300),
    "technical_slidingtackle": (0.362, 0.887, 0.578, 0.218),
    "technical_ballcontrol": (0.507, 0.684, 0.814, 0.878),
    "technical_dribble": (0.362, 0.525, 0.786, 1.000),
    "technical_shortpass": (0.941, 0.799, 0.960, 0.960),
    "technical_highpass": (1.000, 0.775, 0.882, 0.878),
    "technical_header": (0.362, 0.742, 0.658, 0.631),
    "technical_shot": (0.507, 0.490, 0.786, 1.000),
    "technical_volley": (0.362, 0.351, 0.583, 0.713),
    "mental_calmness": (0.796, 0.686, 0.736, 0.796),
    "mental_workrate": (0.796, 0.686, 0.736, 0.796),
    "mental_resilience": (0.796, 0.686, 0.736, 0.796),
    "mental_defensivepositioning": (1.000, 0.899, 0.657, 0.424),
    "mental_offensivepositioning": (0.217, 0.490, 0.786, 1.000),
    "mental_vision": (0.796, 0.782, 0.735, 0.713),
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--cutoff", required=True, help="First UTC date after the opening standings")
    parser.add_argument("--standings", type=Path, required=True)
    parser.add_argument("--fixtures", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    cache = root / "data" / "import"
    clubs = json.loads((root / "tools" / "premier_league_clubs.json").read_text(encoding="utf-8"))
    ids = {code: ident for code, _, _, ident, _ in clubs}
    names = {name: ident for _, name, _, ident, _ in clubs}
    start = args.cutoff + "T00:00:00Z"
    league_id = "premier-league-real-" + args.cutoff + "-grf22-v1"

    with args.standings.open(encoding="utf-8-sig", newline="") as table:
        standings = [
            {"teamId": ids[row["club"]], **{key: int(value) for key, value in row.items() if key != "club"}}
            for row in csv.DictReader(table)
        ]

    team_players = {}
    for code, _, upstream, team, _ in clubs:
        squad = json.loads((cache / f"squad-{upstream}.json").read_text(encoding="utf-8"))
        if squad["team"]["id"] != upstream:
            raise ValueError(f"Wrong squad for {code}")
        team_players[team] = {player["id"]: player for player in squad["players"]}
    appearances = Counter(player for squad in team_players.values() for player in squad)
    ambiguous = {player for player, count in appearances.items() if count > 1}

    athletes = []
    assignments = []
    for team, squad in team_players.items():
        for player in squad.values():
            if player["id"] in ambiguous:
                continue
            position = player.get("position") or "Midfielder"
            if position not in POSITIONS:
                raise ValueError(f"Unsupported position: {position}")
            player_id = f"api-football-{player['id']}"
            athletes.append({
                "id": player_id,
                "profile": {
                    "name": player["name"], "birthDate": None, "preferredFoot": None, "traits": [],
                    "positions": [{"position": value, "proficiency": 85 - 7 * index}
                                  for index, value in enumerate(POSITIONS[position])],
                },
                "attributes": {key: values[list(POSITIONS).index(position)] for key, values in RATINGS.items()},
                "condition": {"fitness": 90, "unavailableUntil": None},
            })
            assignments.append({"athleteId": player_id, "teamId": team, "startsAt": start, "endsAt": None})

    upcoming = []
    schedule = json.loads(args.fixtures.read_text(encoding="utf-8"))["matches"]
    for game in schedule:
        if game["date"] < args.cutoff:
            continue
        if game.get("score", {}).get("ft") is not None:
            raise ValueError("Opening cutoff overlaps a finished fixture")
        # Openfootball supplies the British local kickoff time.
        when = datetime.fromisoformat(f"{game['date']}T{game['time']}")
        kickoff = when.replace(tzinfo=ZoneInfo("Europe/London")).astimezone(timezone.utc)
        home, away = names[game["team1"]], names[game["team2"]]
        upcoming.append({
            "id": f"pl-{home}-{away}", "seasonId": league_id, "home": home, "away": away,
            "kickoff": kickoff.isoformat().replace("+00:00", "Z"), "state": {"Scheduled": {}},
        })

    opening = {
        "id": league_id,
        "setup": {
            "at": start, "seed": 22913, "athletes": athletes, "squads": assignments,
            "coaches": [], "appointments": [],
            "teams": [
                {"id": ident, "name": name, "board": {"chairperson": "执教模式董事会",
                   "ambition": "AvoidRelegation" if ident == "man-utd" else
                               "ChallengeForTitle" if ident in {"arsenal", "man-city", "liverpool"} else "MidTable"}}
                for _, _, _, ident, name in clubs
            ],
        },
        "season": {
            "id": league_id, "name": "英超 2026/27 · 现实开局", "teams": list(ids.values()),
            "startsAt": "2026-08-21T00:00:00Z", "endsAt": "2027-05-31T00:00:00Z",
            "points": {"win": 3, "draw": 1, "loss": 0}, "initialStandings": standings,
        },
        "fixtures": upcoming,
    }
    if len(standings) != 20 or len(schedule) != 380 or sum(row["played"] for row in standings) != 2 * (380 - len(upcoming)):
        raise ValueError("The dated table and schedule do not cover the same season")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(opening, ensure_ascii=False), encoding="utf-8")
    print(f"{len(standings)} clubs, {len(athletes)} players, {len(upcoming)} future fixtures, {len(ambiguous)} ambiguous players excluded")


if __name__ == "__main__":
    main()
