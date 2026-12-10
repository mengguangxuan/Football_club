"""Download the four other top European leagues for the recruitment catalog."""

import argparse
from datetime import date
import json
from pathlib import Path
from time import monotonic, sleep
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
from api_football import read_key


class SquadClient:
    def __init__(self, key):
        self.key = key
        self.next_request = 0.0
        self.requests_left = None
        self.interval = 6.4

    def fetch(self, team_id):
        url = f"https://v3.football.api-sports.io/players/squads?team={team_id}"
        for delay in (10, 30, 65, None):
            if self.requests_left == 0:
                raise RuntimeError("Daily API-Football quota exhausted. Retry with the same --date to reuse the cache.")
            sleep(max(0, self.next_request - monotonic()))
            self.next_request = monotonic() + self.interval
            try:
                request = Request(url, headers={"x-apisports-key": self.key})
                with urlopen(request, timeout=25) as reply:
                    limit = reply.headers.get("x-ratelimit-limit")
                    if limit and limit.isdigit() and int(limit) > 0:
                        self.interval = 60 / int(limit) + 0.4
                        self.next_request = max(self.next_request, monotonic() + self.interval)
                    remaining = reply.headers.get("x-ratelimit-requests-remaining")
                    if remaining and remaining.isdigit():
                        self.requests_left = int(remaining)
                    payload = json.load(reply)
            except HTTPError as error:
                if delay is None or (error.code != 429 and not 500 <= error.code < 600):
                    raise RuntimeError(f"API-Football request for team {team_id} returned HTTP {error.code}") from None
                sleep(65 if error.code == 429 else delay)
                continue
            except (TimeoutError, URLError) as error:
                if delay is None:
                    raise RuntimeError(f"API-Football request for team {team_id} failed: {type(error).__name__}") from None
                sleep(delay)
                continue
            errors = payload.get("errors")
            if errors:
                message = str(errors).replace(self.key, "[hidden]")
                if delay is not None and "minute" in message.lower() and "limit" in message.lower():
                    sleep(65)
                    continue
                raise RuntimeError(f"API-Football did not return team {team_id}: {message}")
            rows = payload.get("response", [])
            if len(rows) != 1 or rows[0]["team"]["id"] != team_id:
                raise RuntimeError(f"API-Football returned no matching squad for team {team_id}")
            return rows[0]


def save_json(path, data):
    temporary = path.with_suffix(".tmp")
    temporary.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
    temporary.replace(path)


def roster_players(squad, team_id):
    if squad["team"]["id"] != team_id:
        raise ValueError(f"Cached squad does not match team {team_id}")
    players = {}
    for item in squad["players"]:
        source_id = item["id"]
        name = item["name"].strip()
        if source_id <= 0 or not name:
            raise ValueError(f"Invalid player identity in team {team_id}")
        players[source_id] = {
            "athleteId": f"api-football-{source_id}",
            "name": name,
            "age": item.get("age"),
            "position": item.get("position"),
            "shirtNumber": item.get("number"),
        }
    if len(players) < 11:
        raise ValueError(f"Squad for team {team_id} has only {len(players)} distinct players")
    return list(players.values())


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--date", type=date.fromisoformat, required=True, help="Roster snapshot date (YYYY-MM-DD)")
    parser.add_argument("--key-file", type=Path)
    args = parser.parse_args()
    tools = Path(__file__).resolve().parent
    season = 2026
    cache = tools.parent / "data" / "import" / f"recruitment-{season}-{args.date}"
    cache.mkdir(parents=True, exist_ok=True)
    clubs = json.loads((tools / f"recruitment_clubs_{season}.json").read_text(encoding="utf-8"))
    client = None
    imported = []
    total = sum(map(len, clubs.values()))

    for league, teams in clubs.items():
        for team_id, name in teams:
            path = cache / f"squad-{team_id}.json"
            if path.exists():
                raw = json.loads(path.read_text(encoding="utf-8"))
                players = roster_players(raw, team_id)
            else:
                if client is None:
                    client = SquadClient(read_key(args.key_file))
                raw = client.fetch(team_id)
                players = roster_players(raw, team_id)
                save_json(path, raw)
            imported.append({"league": league, "teamId": team_id, "name": name, "players": players})
            print(f"[{len(imported)}/{total}] {league} team {team_id}: {len(players)} players", flush=True)

    target = cache / "squads.json"
    save_json(target, {"seasonStart": season, "observedOn": str(args.date), "squads": imported})
    print(target)


if __name__ == "__main__":
    main()
