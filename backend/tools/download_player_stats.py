"""Cache API-Football season statistics within an explicit request budget."""
import argparse
import json
import time
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from api_football import read_key

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "data/import/player-stats"


def targets(max_pages):
    english = json.loads((ROOT / "tools/premier_league_clubs.json").read_text(encoding="utf8"))
    clubs = json.loads((ROOT / "tools/recruitment_clubs_2026.json").read_text(encoding="utf8"))
    preferred = [33, 1346, 55, 40, 42, 50, 49]
    other = [541, 529, 530, 505, 489, 496, 157, 165, 173, 85, 81, 91]
    groups = [preferred + [c[2] for c in english if c[2] not in preferred],
              other + [c[0] for rows in clubs.values() for c in rows if c[0] not in other]]
    # Include the league pages even for players who subsequently changed teams.
    for page in range(1, max_pages + 1):
        yield "league", 39, page
    for group in groups:
        for page in range(1, max_pages + 1):
            for team in group:
                yield "team", team, page


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--key-file", type=Path)
    parser.add_argument("--season", type=int, default=2024)
    parser.add_argument("--budget", type=int, required=True)
    parser.add_argument("--max-pages", type=int, default=3, help="Per league or team, limited by plan")
    args = parser.parse_args()
    if args.budget < 0 or args.max_pages < 1:
        parser.error("Expected non-negative budget and positive max-pages")
    key = read_key(args.key_file)
    CACHE.mkdir(exist_ok=True, parents=True)
    remaining = args.budget
    for kind, ident, page in targets(args.max_pages):
        prefix = f"team{ident}" if kind == "team" else str(ident)
        file = CACHE / f"{prefix}-{args.season}-{page}.json"
        if file.exists():
            continue
        if page > 1:
            previous = CACHE / f"{prefix}-{args.season}-{page-1}.json"
            if not previous.exists() or json.loads(previous.read_text())["paging"]["total"] < page:
                continue
        url = f"https://v3.football.api-sports.io/players?{kind}={ident}&season={args.season}&page={page}"
        for attempt in range(3):
            if remaining <= 0:
                print("Request budget reached")
                return
            remaining -= 1
            try:
                with urlopen(Request(url, headers={"x-apisports-key": key}), timeout=30) as reply:
                    result = json.load(reply)
                    left = reply.headers.get("x-ratelimit-requests-remaining")
                    if left and left.isdigit():
                        remaining = min(remaining, int(left))
            except (URLError, TimeoutError, json.JSONDecodeError) as exc:
                if attempt == 2:
                    raise RuntimeError(f"Cannot download {file.name}: {type(exc).__name__}") from None
                time.sleep(65 if isinstance(exc, HTTPError) and exc.code == 429 else 5)
                continue
            if not result.get("errors"):
                break
            if "rateLimit" not in result["errors"] or attempt == 2:
                raise RuntimeError(str(result["errors"]).replace(key, "[hidden]"))
            time.sleep(65)
        if result["paging"]["current"] != page or not isinstance(result["response"], list):
            raise ValueError("Unexpected page")
        tmp = file.with_suffix(".tmp")
        tmp.write_text(json.dumps(result), encoding="utf8")
        tmp.replace(file)
        print(file.name, len(result["response"]), "budget", remaining, flush=True)
        time.sleep(6.1)


if __name__ == "__main__":
    main()
