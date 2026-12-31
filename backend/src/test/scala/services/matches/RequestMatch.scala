package services.matches

import cats.data.EitherT
import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.dressingroom.api.ReviewMatchParticipationMessage
import services.matches.objects.*
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.SmokeData.*
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}

/** Deterministic final whistle. Use the production review, timeline and transaction without an engine run. */
final case class RequestMatch(write: WorldWrite, playedMs: Option[Int]) extends TimelineWrite:
  val actor = world.value
  protected def command = TimelineCommand.AdvanceMatch
  protected def operationKey = playedMs.asJson
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val end = 5400000
    val score = MatchResult(0, 0)
    val plans = Vector(MatchPlan(home, setup.appointments.headOption, tactic, a.lineup),
      MatchPlan(away, None, tactic, b.lineup))
    val states = plans.flatMap { plan =>
      plan.lineup.starters.map { p =>
        val off = p.athleteId == homeRoster(10).id && playedMs.isDefined
        PlayerState(p.athleteId, if off then LineupStatus.Withdrawn else LineupStatus.OnField(p.slotId),
          Some(0), Some(if off then end - playedMs.getOrElse(0) else end), .7, 0)
      } ++ plan.lineup.substitutes.map { id =>
        val duration = playedMs.filter(_ => id == substitute)
        PlayerState(id, if duration.isDefined then LineupStatus.OnField(slots(10).id) else LineupStatus.Substitute,
          duration.map(end - _), duration.map(_ => end), 1, 0)
      }
    }
    val detail = DetailedMatch(MatchClock(end, 1), ManagerPhase.FullTime, score, plans, athletes, states, Vector.empty)
    val id = MatchId(write.operationId)
    val game = Match(id, season, home, away, step.at.instant, MatchState.Finished(score, Some(detail)))
    for
      _ <- EitherT.liftF(MatchVersionTable.append(c, world, step.at.revision, Vector(game)))
      events <- EitherT(ReviewMatchParticipationMessage(step, id, setup.appointments).plan(c))
    yield CareerEvent.MatchFinished(id) +: events
