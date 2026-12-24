"""Join the November 2026 minmaxer snapshot to the five-league rosters."""
from european_values import extend
import csv
import html
import io
import json
import unicodedata
import zipfile
from collections import defaultdict
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "backend/data/import"
OUTPUT = ROOT / "frontend/src/pages/transfers/marketValues.json"
CLUBS = {
    "arsenal": 11, "aston-villa": 405, "bournemouth": 989, "brentford": 1148,
    "brighton": 1237, "chelsea": 631, "coventry": 990, "crystal-palace": 873,
    "everton": 29, "fulham": 931, "hull": 3008, "ipswich": 677, "leeds": 399,
    "liverpool": 31, "man-city": 281, "man-utd": 985, "newcastle": 762,
    "nottingham-forest": 703, "sunderland": 289, "tottenham": 148,
}
# Reviewed against the opening club, shirt number and age. Only valid for this snapshot.
ALIASES = {
    "Kepa": "Kepa Arrizabalaga", "Gabriel Magalhães": "Gabriel", "M. Cissé": "Modou Kéba Cissé",
    "Alysson Edward": "Alysson", "B. Doak": "Ben Gannon-Doak", "E. Kroupi": "Junior Kroupi",
    "E. Diouf": "El Hadji Malick Diouf", "Gustavo Gomes": "Gustavo Nunes", "Thiago": "Igor Thiago",
    "José María Andrés Baixauli": "Chema Andrés", "O. Azeez": "Femi Azeez",
    "Joshua Kofi Acheampong": "Josh Acheampong", "J. Bynoe-Gittens": "Jamie Gittens",
    "Geovany Tcherno Quenda": "Geovany Quenda", "Caleb Marfo Yirenkyi": "Caleb Yirenkyi",
    "Óscar Steven Zambrano Preciado": "Óscar Zambrano", "S. Egeli": "Sindre Walle Egeli",
    "Alisson Becker": "Alisson", "Vitor Nunes": "Vitor Reis", "John": "John Victor",
    "Jair": "Jair Cunha", "Reinildo": "Reinildo Mandava", "J. Bi": "Jocelin Ta Bi",
    "J. van Hecke": "Jan Paul van Hecke",
}


def key(name):
    text = html.unescape(name).casefold().translate(str.maketrans("øłđ", "old"))
    words = "".join(c for c in unicodedata.normalize("NFD", text) if c.isalpha() or c == " ").split()
    return (words[0][0], *words[1:]) if len(words) > 1 else tuple(words)


def build(setup, rows):
    clubs = {m["athleteId"]: CLUBS[m["teamId"]] for m in setup["squads"]}
    index = defaultdict(list)
    for row in rows:
        if row["league"] == "Premier League":
            index[int(row["club_id"]), key(row["name"])].append(row)
    result, used = {}, set()
    for player in setup["athletes"]:
        pid, name = player["id"], player["profile"]["name"]
        matches = index[clubs[pid], key(ALIASES.get(name, name))]
        if len(matches) != 1 or not matches[0]["market_value_eur"]:
            continue
        row = matches[0]
        tm = int(row["player_id"])
        amount = int(row["market_value_eur"])
        as_of = date.fromisoformat(row["market_value_date"])
        if tm in used or pid in result or amount <= 0 or as_of > date(2026, 11, 19):
            raise ValueError(f"Invalid valuation or duplicate link for {pid} / {tm}")
        used.add(tm)
        result[pid] = dict(transfermarktId=tm, eur=amount, date=as_of.isoformat())
    return result


if __name__ == "__main__":
    setup = json.loads((DATA / "individual-opening.json").read_text(encoding="utf8"))["setup"]
    with zipfile.ZipFile(DATA / "transfermarkt-2026-11.zip") as z:
        raw = z.read("transfermarkt_player_market_values_2026_11.csv")
    rows = list(csv.DictReader(io.StringIO(raw.decode("utf-8-sig"))))
    values = build(setup, rows)
    squads = json.loads((DATA / "recruitment-2026-2026-12-11/squads.json").read_text(encoding="utf8"))["squads"]
    totals = extend(values, squads, rows, key)
    (ROOT / "backend/src/main/resources/market-squads.json").write_text(
        json.dumps(totals, sort_keys=True, indent=2) + "\n", encoding="utf8")
    lines = [f'  {json.dumps(pid)}: {json.dumps(values[pid])}' for pid in sorted(values)]
    OUTPUT.write_text("{\n" + ",\n".join(lines) + "\n}\n", encoding="utf8")
    print(len(values), "players with reference values")
