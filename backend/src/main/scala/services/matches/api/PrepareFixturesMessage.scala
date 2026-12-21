package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.api.GetSeasonMessage
import services.competition.objects.SeasonId
import services.matches.objects.Match
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

/** Install the opening schedule once, in the same transaction as the season. */
final case class PrepareFixturesMessage(step: WriteStep, seasonId: SeasonId, fixtures: Vector[Match])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(connection))
      season <- EitherT(GetSeasonMessage(step.at, seasonId).plan(connection))
      _ <- EitherT(InstallOpeningFixturesMessage(step.at, season, fixtures).plan(connection))
    yield ()).value
