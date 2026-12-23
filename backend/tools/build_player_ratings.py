"""Build a reproducible initial-rating snapshot from locally cached rosters and statistics."""
import argparse
from collections import Counter
import json
from pathlib import Path

from player_ratings import estimate, physical_value

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "data/import"


def load(file):
    return json.loads(file.read_text(encoding="utf8"))


def roster(recruitment):
    candidates = []
    for _, _, team, _, _ in load(ROOT / "tools/premier_league_clubs.json"):
        candidates.extend(load(CACHE / f"squad-{team}.json")["players"])
    counts = Counter(p["id"] for p in candidates)
    people = {f"api-football-{p['id']}": p for p in candidates if counts[p["id"]] == 1}
    for squad in recruitment["squads"]:
        for p in squad["players"]:
            old = people.setdefault(p["athleteId"], p)
            if any(old.get(k) != p.get(k) for k in ("name", "age", "position")):
                raise ValueError("Conflicting roster identity: " + p["athleteId"])
    return people


def records(folder, season):
    profiles, best = {}, {}
    for file in sorted(folder.glob(f"*-{season}-*.json")):
        page = load(file)
        if page.get("errors") or page["get"] != "players":
            raise ValueError(f"Invalid statistics page: {file.name}")
        for item in page["response"]:
            person = item["player"]
            key = f"api-football-{person['id']}"
            profiles[key] = person
            # Do not sum duplicates across team and league pages or across transfers.
            for stat in item["statistics"]:
                minutes = stat["games"]["minutes"] or 0
                if stat["league"]["season"] != season or minutes <= 0:
                    continue
                if key not in best or minutes > best[key]["games"]["minutes"]:
                    best[key] = stat
    return profiles, best


def rating(key, player, profile, stats):
    position = player.get("position") or "Midfielder"
    minutes = stats.get("games", {}).get("minutes", 0)
    measured = bool(physical_value(profile.get("height"), 145, 220)
                    or physical_value(profile.get("weight"), 45, 125))
    source = "MatchStats" if minutes else "BodyProfile" if measured else "Roster"
    return dict(athleteId=key, name=player["name"], position=position, age=player.get("age"),
                source=source, minutes=minutes, competition=stats.get("league", {}).get("id"),
                attributes=estimate(position, player.get("age"), profile, stats))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--recruitment", type=Path, required=True)
    parser.add_argument("--season", type=int, default=2024)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    recruitment = load(args.recruitment)
    people = roster(recruitment)
    profiles, best = records(CACHE / "player-stats", args.season)
    if not people.keys() & best.keys():
        parser.error("No matching season statistics. Download player pages first.")
    players = [rating(k, people[k], profiles.get(k, {}), best.get(k, {})) for k in sorted(people)]
    snapshot = dict(model="grf22-estimate-v1", seasonStart=recruitment["seasonStart"],
                    statsSeason=args.season, players=players)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(snapshot, ensure_ascii=False, sort_keys=True), encoding="utf8")
    print(len(players), Counter(p["source"] for p in players))


if __name__ == "__main__":
    main()
