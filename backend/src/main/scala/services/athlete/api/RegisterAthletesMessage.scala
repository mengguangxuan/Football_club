package services.athlete.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.tables.AthleteVersionTable.AthleteVersionTable
import services.career.objects.CareerError
import services.athlete.objects.Athlete
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class RegisterAthletesMessage(step: WriteStep, players: Vector[Athlete])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(connection))
      _ <- EitherT.cond[IO](step.at.revision == 0, (), CareerError.InvalidState("Expected an opening revision"))
      _ <- EitherT(ValidateAthletesMessage(players).plan(connection))
      _ <- EitherT.liftF(AthleteVersionTable.appendChanged(connection, step, players))
    yield ()).value
