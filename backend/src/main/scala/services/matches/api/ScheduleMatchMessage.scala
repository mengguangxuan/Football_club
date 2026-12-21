package services.matches.api

import services.competition.objects.SeasonId
import cats.effect.IO
import cats.data.EitherT
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}
import services.competition.api.GetSeasonMessage
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.objects.{Match, MatchId, MatchState}
import services.squad.objects.TeamId
import services.career.objects.apiTypes.WorldWrite
import services.matches.utils.FixtureRules
import services.matches.tables.MatchVersionTable.MatchVersionTable

final case class ScheduleMatchMessage(
  write: WorldWrite,
  actor: String,
  matchId: MatchId,
  seasonId: SeasonId,
  home: TeamId,
  away: TeamId,
  kickoff: java.time.Instant
) extends TimelineWrite:
  protected def command = TimelineCommand.ScheduleMatch
  protected def operationKey = this.asJson
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    val fixture = Match(matchId, seasonId, home, away, kickoff, MatchState.Scheduled)
    for
      season <- EitherT(GetSeasonMessage(at, seasonId).plan(c))
      conflicts <- EitherT.liftF(MatchVersionTable.conflict(c, at, fixture))
      _ <- EitherT.fromEither[IO](FixtureRules.validateSchedule(at.instant, Vector(season), conflicts, fixture))
      _ <- EitherT.liftF(MatchVersionTable.append(c, at.worldId, step.at.revision, Vector(fixture)))
    yield Vector(CareerEvent.MatchScheduled(matchId))

object ScheduleMatchMessage:
  given Encoder[ScheduleMatchMessage] = deriveEncoder
  given Decoder[ScheduleMatchMessage] = deriveDecoder
