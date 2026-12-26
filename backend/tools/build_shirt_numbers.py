"""Build club-specific shirt references for the December 2026 English opening."""
import csv
import io
import json
import zipfile
from collections import Counter
from pathlib import Path

from build_market_values import CLUBS, DATA, build

# Premier League 2026/27 squad pages resolve youth-team numbers in the API cache.
# Keys are API-Football player IDs, always scoped to the opening club.
REVIEWED = {
    "arsenal": {557504: 60},
    "bournemouth": {626383: 51, 573755: 53},
    "brighton": {553958: 49},
    "chelsea": {458588: 37, 586131: 31},
    "crystal-palace": {557414: 54, 557584: 60, 682326: 65, 380679: 38, 557413: 86, 683137: 58},
    "fulham": {349684: 34, 557473: 35},
    "leeds": {389303: 50, 328116: 49},
    "man-city": {451583: 61, 637701: 76},
    "man-utd": {284382: 45, 402330: 56, 383770: 38},
    "newcastle": {365988: 31, 628328: 76, 323009: 48, 395773: 49, 401389: 50, 568107: 44},
    "nottingham-forest": {329358: 63},
    "tottenham": {380689: 52, 310531: None},  # 7 belongs to Xavi Simons, absent from the opening.
}


def reference(club, players, members, verified):
    numbers = {}
    reviewed = {f"api-football-{pid}": n for pid, n in REVIEWED.get(club, {}).items()}
    for p in players:
        pid = f"api-football-{p['id']}"
        if pid not in members:
            continue
        number = reviewed.get(pid, verified.get(pid, p.get("number")))
        if isinstance(number, int) and 1 <= number <= 99:
            numbers[pid] = number
    # Preserve known senior shirts. Never pick a winner by array position.
    counts = Counter(numbers.values())
    result = {pid: n for pid, n in numbers.items() if counts[n] == 1 or pid in verified or pid in reviewed}
    if len(set(result.values())) != len(result):
        raise ValueError(f"Review conflicting verified shirts in {club}")
    return dict(sorted(result.items(), key=lambda pair: pair[1]))


def main():
    setup = json.loads((DATA / "individual-opening.json").read_text(encoding="utf8"))["setup"]
    with zipfile.ZipFile(DATA / "transfermarkt-2026-11.zip") as z:
        rows = list(csv.DictReader(io.StringIO(z.read("transfermarkt_player_market_values_2026_11.csv")
                                               .decode("utf-8-sig"))))
    links = build(setup, rows)
    shirts = {int(r["player_id"]): int(r["shirt_number"]) for r in rows
              if r["league"] == "Premier League" and r["shirt_number"].isdigit()}
    verified = {k: shirts[v["transfermarktId"]] for k, v in links.items() if v["transfermarktId"] in shirts}
    clubs = json.loads(Path(__file__).with_name("premier_league_clubs.json").read_text(encoding="utf8"))
    result = {}
    for _, _, upstream, club, _ in clubs:
        members = {s["athleteId"] for s in setup["squads"] if s["teamId"] == club}
        players = json.loads((DATA / f"squad-{upstream}.json").read_text(encoding="utf8"))["players"]
        result[club] = reference(club, players, members, verified)
        print(club, len(result[club]), "/", len(members))
    if result.keys() != CLUBS.keys():
        raise ValueError("Club snapshot mismatch")
    output = DATA.parents[1] / "src/main/resources/shirt-numbers-2026.json"
    output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf8")


if __name__ == "__main__":
    main()
