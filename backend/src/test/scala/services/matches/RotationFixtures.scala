package services.matches

import cats.effect.IO
import java.sql.Connection
import services.matches.objects.*
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.SmokeData.*

object RotationFixtures:
  def save(c: Connection, revision: Long): IO[Unit] =
    val score = MatchResult(0, 0)
    val end = 5400000
    def observations(lineup: Lineup) =
      lineup.starters.map(p => PlayerState(p.athleteId, LineupStatus.OnField(p.slotId),
        Some(0), Some(end), .7, 0)) ++ lineup.substitutes.map(id =>
        PlayerState(id, LineupStatus.Substitute, None, None, 1.0, 0))
    def game(name: String, second: Int, enter: Option[Int]) =
      val states = observations(a.lineup).map { p =>
        if p.athleteId == homeRoster(1).id then
          p.copy(status = LineupStatus.Dismissed, leftMs = Some(3600000))
        else if enter.nonEmpty && p.athleteId == homeRoster(10).id then
          p.copy(status = LineupStatus.Withdrawn, leftMs = enter)
        else if enter.nonEmpty && p.athleteId == substitute then
          p.copy(status = LineupStatus.OnField(slots(10).id), enteredMs = enter, leftMs = Some(end))
        else p
      }
      val plans = Vector(MatchPlan(home, setup.appointments.headOption, tactic, a.lineup),
        MatchPlan(away, None, tactic, b.lineup))
      val full = DetailedMatch(MatchClock(end, 1), ManagerPhase.FullTime, score, plans, athletes,
        states ++ observations(b.lineup), Vector.empty)
      Match(MatchId(name), season, home, away, start.plusSeconds(second), MatchState.Finished(score, Some(full)))
    val summary = Match(MatchId("summary"), season, away, home, start.plusSeconds(40),
      MatchState.Finished(score, None))
    MatchVersionTable.append(c, world, revision, Vector(game("together", 10, Some(2700000)),
      game("adjacent", 20, Some(3600000)), game("unused", 30, None), summary,
      game("final-tick", 50, Some(end)), summary.copy(id = MatchId("later"), state = MatchState.Scheduled)))
