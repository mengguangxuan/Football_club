package services.competition.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.objects.CompetitionSeason
import services.competition.tables.SeasonTable.SeasonTable
import services.squad.api.ValidateRegisteredTeamsMessage
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class RegisterSeasonMessage(step: WriteStep, season: CompetitionSeason)
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(connection))
      _ <- EitherT(ValidateSeasonMessage(season).plan(connection))
      _ <- EitherT(ValidateRegisteredTeamsMessage(step.at, season.teams).plan(connection))
      inserted <- EitherT.liftF(SeasonTable.insert(connection, step, season))
      _ <- EitherT.cond[IO](inserted, (), CareerError.Conflict("Season ID already exists"))
    yield ()).value
