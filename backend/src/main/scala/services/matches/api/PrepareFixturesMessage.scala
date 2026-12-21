package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerError
import services.competition.api.GetSeasonMessage
import services.competition.objects.SeasonId
import services.matches.objects.Match
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

/** Install the opening schedule once, in the same transaction as the season. */
final case class PrepareFixturesMessage(step: WriteStep, seasonId: SeasonId, fixtures: Vector[Match])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(connection))
      _ <- EitherT.cond[IO](step.at.revision == 0, (), CareerError.InvalidState("Expected opening revision"))
      season <- EitherT(GetSeasonMessage(step.at, seasonId).plan(connection))
      existing <- EitherT.liftF(MatchVersionTable.nextKickoff(connection, step.at, Instant.MAX))
      _ <- EitherT.cond[IO](existing.isEmpty, (), CareerError.Conflict("Schedule already installed"))
      _ <- EitherT(ValidateFixturesMessage(step.at.instant, season, fixtures).plan(connection))
      _ <- EitherT.liftF(MatchVersionTable.append(connection, step, fixtures))
    yield ()).value
