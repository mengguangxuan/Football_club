"""Download the mapped first-team squads into the ignored backend data directory."""

import argparse
import json
import os
from pathlib import Path
import re
from time import sleep
from urllib.request import Request, urlopen


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--key-file", type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    cache = root / "data" / "import"
    cache.mkdir(parents=True, exist_ok=True)
    key = os.environ.get("API_FOOTBALL_KEY", "").strip()
    if not key and args.key_file:
        keys = set(re.findall(r"(?i)\b[0-9a-f]{32}\b", args.key_file.read_text(encoding="utf-8-sig")))
        if len(keys) == 1:
            key = keys.pop()
    if not re.fullmatch(r"(?i)[0-9a-f]{32}", key):
        parser.error("Set API_FOOTBALL_KEY or supply a local --key-file.")
    clubs = json.loads((root / "tools" / "premier_league_clubs.json").read_text(encoding="utf-8"))

    def download(club):
        code, _, upstream_id, _, _ = club
        target = cache / f"squad-{upstream_id}.json"
        if not target.exists():
            url = f"https://v3.football.api-sports.io/players/squads?team={upstream_id}"
            for delay in (1, 15, 45):
                sleep(delay)
                with urlopen(Request(url, headers={"x-apisports-key": key}), timeout=30) as reply:
                    payload = json.load(reply)
                errors = payload.get("errors", {})
                if not isinstance(errors, dict) or not any("limit" in str(value).lower() for value in errors.values()):
                    break
            response = payload.get("response", [])
            if payload.get("errors") or len(response) != 1:
                message = str(payload.get("errors", {})).replace(key, "[hidden]")
                raise RuntimeError(f"API-Football did not return squad {code}: {message}")
            squad = response[0]
            if squad["team"]["id"] != upstream_id or len(squad["players"]) < 11:
                raise RuntimeError(f"Unexpected squad {code}")
            target.write_text(json.dumps(squad, ensure_ascii=False), encoding="utf-8")
        squad = json.loads(target.read_text(encoding="utf-8"))
        return code, len(squad["players"])

    squads = [download(club) for club in clubs]
    print(f"Verified {len(squads)} squads, {sum(count for _, count in squads)} roster entries")


if __name__ == "__main__":
    main()
