package services.athlete.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.{Athlete, AthleteAttributes}
import services.career.objects.CareerError
import services.system.api.APIMessage

final case class ValidateAthletesMessage(players: Vector[Athlete]) extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] = IO.delay {
    val valid = players.forall { player =>
      val positions = player.profile.positions
      player.id.value.trim.nonEmpty && player.profile.name.trim.nonEmpty && AthleteAttributes.valid(player.attributes) &&
        player.condition.fitness >= 0 && player.condition.fitness <= 100 && positions.nonEmpty &&
        positions.map(_.position).distinct.size == positions.size &&
        positions.forall(p => p.proficiency >= 0 && p.proficiency <= 100)
    }
    Either.cond(valid && players.map(_.id).distinct.size == players.size, (),
      CareerError.InvalidInput("Invalid opening athletes"))
  }
