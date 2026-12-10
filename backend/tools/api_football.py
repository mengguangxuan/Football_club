"""Read the project's local API-Football credential without logging it."""

import os
import re


def read_key(key_file):
    key = os.environ.get("API_FOOTBALL_KEY", "").strip()
    if not key and key_file:
        keys = set(re.findall(r"(?i)\b[0-9a-f]{32}\b", key_file.read_text(encoding="utf-8-sig")))
        if len(keys) == 1:
            key = keys.pop()
    if not re.fullmatch(r"(?i)[0-9a-f]{32}", key):
        raise ValueError("Set API_FOOTBALL_KEY or supply a local --key-file.")
    return key
