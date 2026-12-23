"""Combine downloaded squads, a dated league table, and openfootball's future fixtures."""

import argparse
from collections import Counter
import csv
from datetime import datetime, timezone
from hashlib import sha256
import json
from pathlib import Path
from zoneinfo import ZoneInfo

from player_ratings import POSITIONS


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--cutoff", required=True, help="First UTC date after the opening standings")
    parser.add_argument("--standings", type=Path, required=True)
    parser.add_argument("--fixtures", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--ratings", type=Path, required=True, help="Output from build_player_ratings.py")
    args = parser.parse_args()
    snapshot = json.loads(args.ratings.read_text(encoding="utf8"))
    ratings = {row["athleteId"]: row["attributes"] for row in snapshot["players"]}
    if len(ratings) != len(snapshot["players"]):
        parser.error("Duplicate athlete ratings")
    fingerprint = sha256(args.ratings.read_bytes()).hexdigest()[:12]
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
                "attributes": ratings[player_id],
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
        "id": f"{league_id}-{fingerprint}",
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
