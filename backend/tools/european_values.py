"""Reviewed API-Football -> Transfermarkt club links for the 2026-11 snapshot."""
from collections import defaultdict

CLUB_LINKS = {
    531:621, 727:331, 530:13, 542:1108, 797:1531, 529:131, 546:3709, 539:3368,
    535:1084, 538:940, 544:897, 540:714, 728:367, 543:150, 541:418, 4665:630,
    548:681, 536:368, 532:1049, 533:1050,
    489:5, 1579:2919, 502:430, 497:12, 499:800, 500:1025, 490:1390, 895:1047,
    505:46, 512:8970, 495:252, 496:506, 523:130, 487:398, 492:6195, 503:416,
    867:1005, 488:6574, 494:410, 517:607,
    192:3, 182:89, 164:39, 168:15, 165:16, 163:18, 169:24, 170:167, 157:27,
    174:33, 175:41, 173:23826, 160:60, 185:127, 1660:64, 162:86, 167:533, 172:79,
    108:290, 91:162, 77:1420, 110:1095, 97:1158, 111:738, 1298:1164, 79:1082,
    84:417, 80:1041, 81:244, 114:10004, 85:583, 95:667, 116:826, 106:3911,
    94:273, 96:415,
}


# Reviewed name variants, restricted to this snapshot, same club and player ID.
ALIASES = {
    336594: "Pablo Barrios", 182219: "Álex Baena", 323935: "Giuliano Simeone",
    927: "Kang-in Lee", 295880: "Yeremay Hernández", 340626: "Fermín López",
    396623: "Pau Cubarsí", 284300: "Álvaro Carreras", 474591: "Christ Inao Oulaï",
    18748: "Pedro Gonçalves", 386305: "Jacobo Ramón", 26845: "Anastasios Douvikas",
    345808: "Pio Esposito", 237129: "Pape Matar Sarr", 409215: "Joane Gadou",
    413065: "Noahkai Banks", 2897: "Min-jae Kim", 67889: "Hákon Arnar Haraldsson",
    307835: "Lucas Beraldo", 440147: "Karim Coulibaly",
}


def extend(values, squads, rows, key):
    by_club = defaultdict(list)
    for row in rows:
        by_club[int(row["club_id"])].append(row)
    used = {v["transfermarktId"] for v in values.values()}
    totals = {}
    assert len(squads) == len(set(CLUB_LINKS.values())) == 76
    for club in squads:
        source = club["teamId"]
        roster = by_club[CLUB_LINKS[source]]
        assert roster and all(r["league"].replace(" ", "") == club["league"] for r in roster)
        totals[f"market-{source}"] = sum(int(r["market_value_eur"] or 0) for r in roster)
        for p in club["players"]:
            pid = p["athleteId"]
            if source == 532 and pid == "api-football-41157":  # André Almeida also listed at Racing
                continue
            name = ALIASES.get(int(pid.removeprefix("api-football-")), p["name"])
            matches = [r for r in roster if key(r["name"]) == key(name)]
            if any(other != p and key(other["name"]) == key(p["name"]) for other in club["players"]):
                matches = [r for r in matches if r["shirt_number"] == str(p["shirtNumber"]) and p["age"] and abs(int(r["age"] or 0) - p["age"]) <= 1]
            if len(matches) != 1:
                continue
            row = matches[0]
            tm = int(row["player_id"])
            amount = int(row["market_value_eur"] or 0)
            if amount <= 0 or not row["market_value_date"]:
                continue
            if tm in used or pid in values:
                raise ValueError(f"Duplicate match {pid} {tm}")
            used.add(tm)
            values[pid] = dict(transfermarktId=tm, eur=amount, date=row["market_value_date"])
    return totals
