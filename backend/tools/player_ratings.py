"""Estimate GRF base abilities. These are model outputs, not vendor ratings."""
from math import isfinite
import re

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


def clamp(v):
    return max(-1.0, min(1.0, v))


def physical_value(raw, low, high):
    match = re.fullmatch(r"([0-9]+)(?:\s*(?:cm|kg))?", str(raw))
    if match and low <= int(match[1]) <= high:
        return int(match[1])


def estimate(position, age, profile, stats):
    """Use one season/competition row. Missing observations have zero influence."""
    role = list(POSITIONS).index(position)
    # Leave headroom even for attributes where the previous template was 1.0.
    base = {k: .66 + .68 * (v[role] - .72) for k, v in RATINGS.items()}
    keeper = role == 0
    age = age if isinstance(age, int) and 14 <= age <= 55 else 26
    maturity = clamp((age - 24) / 8)
    speed = clamp((26 - age) / 9)
    experience = -min(.075, max(0, 22 - age) * .012)
    height = physical_value(profile.get("height"), 145, 220)
    weight = physical_value(profile.get("weight"), 45, 125)
    reach = clamp(((height or 182) - 182) / 13)
    mass = clamp(((weight or 76) - 76) / 15)
    minutes = stats.get("games", {}).get("minutes") or 0
    confidence = minutes / (minutes + 720)

    def value(field):
        group, key = field.split(".")
        raw = (stats.get(group) or {}).get(key)
        try:
            n = float(raw)
            return n if isfinite(n) and n >= 0 else None
        except (ValueError, TypeError):
            return None

    def per90(field, centers, span):
        n = value(field)
        if not minutes or n is None:
            return 0
        return confidence * clamp((90 * n / minutes - centers[role]) / span)

    def ratio(a, b, center, span, prior):
        n, count = value(a), value(b)
        if not count or n is None or n > count:
            return 0
        return count / (count + prior) * clamp((n / count - center) / span)

    rating = value("games.rating")
    quality = confidence * clamp((rating - 6.8) / .8) if rating and rating <= 10 else 0
    workload = confidence * clamp((minutes - 1250) / 1700)
    duel = ratio("duels.won", "duels.total", .5, .20, 65)
    take_on = ratio("dribbles.success", "dribbles.attempts", .5, .28, 25)
    accuracy = ratio("shots.on", "shots.total", .36, .24, 28)
    passing = per90("passes.total", (25, 45, 40, 23), 32)
    creation = per90("passes.key", (.04, .55, 1.15, 1.1), 1.45)
    assists = per90("goals.assists", (.01, .06, .12, .15), .25)
    dribble = per90("dribbles.success", (.05, .42, .8, 1.1), 1.5)
    tackle = per90("tackles.total", (.05, 1.6, 1.6, .8), 1.7)
    read_play = per90("tackles.interceptions", (.05, 1.1, .9, .35), 1)
    block = per90("tackles.blocks", (.05, .7, .3, .12), .8)
    shot = per90("shots.total", (.05, .7, 1.4, 2.4), 2)
    goals = per90("goals.total", (0, .06, .13, .32), .4)
    saves = per90("goals.saves", (3, 0, 0, 0), 2) if keeper else 0
    cards = per90("cards.yellow", (.07, .2, .2, .12), .3)
    changes = {
        "physical_balance": .08 * duel + .04 * mass,
        "physical_reaction": .05 * read_play + .07 * saves + .04 * block,
        "physical_acceleration": .07 * speed + .04 * dribble - .018 * mass,
        "physical_velocity": .08 * speed + .035 * dribble,
        "physical_stamina": .10 * workload + .03 * speed,
        "physical_agility": .055 * speed + .055 * take_on - .035 * reach,
        "physical_shotpower": .04 * mass + .04 * shot,
        "technical_standingtackle": .12 * tackle + .05 * duel,
        "technical_slidingtackle": .065 * tackle + .035 * block - .025 * cards,
        "technical_ballcontrol": .06 * take_on + .04 * dribble + .04 * passing,
        "technical_dribble": .11 * dribble + .07 * take_on,
        "technical_shortpass": .065 * passing + .065 * creation + .025 * assists,
        "technical_highpass": .065 * creation + .045 * passing,
        "technical_header": .075 * reach + .055 * duel,
        "technical_shot": .10 * accuracy + .085 * goals,
        "technical_volley": .035 * accuracy + .03 * goals,
        "mental_calmness": .045 * maturity - .04 * cards + .035 * accuracy,
        "mental_workrate": .065 * workload + .04 * tackle + .03 * read_play,
        "mental_resilience": .04 * workload + .025 * maturity,
        "mental_defensivepositioning": .085 * read_play + .06 * block + .03 * maturity,
        "mental_offensivepositioning": .07 * shot + .055 * goals + .035 * creation,
        "mental_vision": .16 * creation + .06 * assists + .025 * maturity,
    }
    if changes.keys() != base.keys():
        raise ValueError("Incomplete GRF attribute model")
    return {key: round(min(.99, max(.1, v + changes[key] + .058 * quality + experience)), 4)
            for key, v in base.items()}
