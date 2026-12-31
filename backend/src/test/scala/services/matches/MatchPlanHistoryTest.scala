package services.matches

import io.circe.syntax.*
import services.matches.objects.*
import services.matches.objects.apiTypes.{MatchPlanUse, PlanInterval, PlanUsage, TacticVersionRef}
import services.matches.utils.MatchPlanHistory
import services.system.SmokeData.*
import services.tactics.objects.TacticId

object MatchPlanHistoryTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val v1 = TacticVersionRef(tacticId, 1)
    val v2 = v1.copy(version = 2)
    val other = TacticVersionRef(TacticId("narrow"), 1)
    val opening = MatchPlan(home, None, tactic, a.lineup)
    val rival = MatchPlan(away, None, revised, b.lineup)
    val changed = opening.copy(tactic = revised)
    val alternative = opening.copy(tactic = tactic.copy(id = other.tacticId))
    val zero = MatchClock(0, 0)
    val switch = MatchClock(2700000, 3)
    val back = MatchClock(2700000, 4)
    val end = MatchClock(5400000, 5)
    val before = DetailedMatch(zero, ManagerPhase.PreMatch, MatchResult(0, 0), Vector(opening, rival),
      athletes, Vector.empty, Vector.empty)
    val game = Match(fixture, season, home, away, kickoff, MatchState.Scheduled)
    def find(state: MatchState, versions: TacticVersionRef*) =
      val result = MatchPlanHistory.find(game.copy(state = state), home, versions.toSet)
      assert(result.asJson.as[Option[MatchPlanUse]].contains(result))
      result.map(_.usage)

    assert(find(MatchState.Scheduled, v1).isEmpty)
    assert(find(MatchState.Playing(before), v1).contains(PlanUsage.Registered(v1)))
    assert(find(MatchState.Playing(before), v2).isEmpty)
    assert(find(MatchState.Finished(before.score, None), v1).contains(PlanUsage.NoDetail))

    val half = before.copy(phase = ManagerPhase.HalfTime, clock = MatchClock(2700000, 2),
      pending = Vector(changed, rival.copy(tactic = alternative.tactic)),
      events = Vector(Timed(MatchClock(1000, 1), rival.copy(tactic = alternative.tactic)),
        Timed(MatchClock(2000, 2), opening.copy(lineup = a.lineup.copy(substitutes = Vector.empty)))))
    assert(find(MatchState.Playing(half), v2).contains(PlanUsage.Played(half.phase, Vector.empty, Some(v2))))
    assert(find(MatchState.Playing(half), other).isEmpty)
    assert(find(MatchState.Playing(half), v1).contains(PlanUsage.Played(half.phase,
      Vector(PlanInterval(v1, zero, half.clock, active = true)), None)))
    val full = half.copy(phase = ManagerPhase.FullTime, pending = Vector.empty, clock = end,
      events = half.events ++ Vector(Timed(back, opening), Timed(switch, alternative), Timed(end, FullTime)))
    val finished = MatchState.Finished(full.score, Some(full))
    val initial = PlanInterval(v1, zero, switch, active = false)
    val returned = PlanInterval(v1, back, end, active = false)
    assert(find(finished, v1).contains(PlanUsage.Played(full.phase, Vector(initial, returned), None)))
    assert(find(finished, v1, other).contains(PlanUsage.Played(full.phase,
      Vector(initial, PlanInterval(other, switch, back, active = false), returned), None)))
    assert(find(finished, v2).isEmpty)
