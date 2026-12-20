package services.athlete.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.tables.AthleteVersionTable.AthleteVersionTable
import services.career.objects.CareerError
import services.squad.objects.{Athlete, AthleteAttributes}
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class RegisterAthletesMessage(step: WriteStep, players: Vector[Athlete])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    val valid = players.forall { player =>
      val positions = player.profile.positions
      player.id.value.trim.nonEmpty && player.profile.name.trim.nonEmpty && AthleteAttributes.valid(player.attributes) &&
        player.condition.fitness >= 0 && player.condition.fitness <= 100 && positions.nonEmpty &&
        positions.map(_.position).distinct.size == positions.size &&
        positions.forall(p => p.proficiency >= 0 && p.proficiency <= 100)
    }
    if step.at.revision != 0 || !valid || players.map(_.id).distinct.size != players.size then
      IO.pure(Left(CareerError.InvalidInput("Invalid opening athletes")))
    else ValidateStepMessage(step).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(_) => AthleteVersionTable.appendChanged(connection, step, players).as(Right(()))
    }
