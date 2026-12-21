package services.matches.utils

import services.matches.objects.{MatchId, MatchResult}
import services.athlete.objects.Athlete
import services.squad.objects.apiTypes.SquadAt

private[matches] object SummaryRules:
  def simulateScore(seed: Long, matchId: MatchId, athletes: Vector[Athlete], homeRoster: SquadAt, awayRoster: SquadAt): MatchResult =
    val random = new scala.util.Random(seed ^ matchId.value.hashCode.toLong)
    def strength(roster: SquadAt): Double =
      val squad = athletes.filter(a => roster.available.contains(a.id))
      val attack = squad.map(a => (100.0 * (a.attributes.technicalShot + a.attributes.technicalShortPass) + a.condition.fitness) / 3.0)
        .sorted(Ordering.Double.TotalOrdering.reverse).take(11)
      attack.sum / 11
    def goals(own: Double, other: Double): Int =
      val probability = (0.22 + (own - other) / 180).max(0.05).min(0.65)
      (1 to 6).count(_ => random.nextDouble() < probability)
    val (homeStrength, awayStrength) = (strength(homeRoster), strength(awayRoster))
    MatchResult(goals(homeStrength, awayStrength), goals(awayStrength, homeStrength))
