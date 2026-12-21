package services.squad.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.squad.objects.{Coach, CoachAppointment, SquadMembership, Team}
import services.squad.utils.RegistrationRules
import services.system.api.APIMessage

/** Validate an imported roster before any athlete records have been stored. */
final case class ValidateSquadRegistrationMessage(teams: Vector[Team], coaches: Vector[Coach],
    members: Vector[SquadMembership], appointments: Vector[CoachAppointment], athletes: Set[AthleteId])
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] = IO.delay {
    RegistrationRules.check(teams, coaches, members, appointments).flatMap(_ =>
      Either.cond(members.forall(m => athletes(m.athleteId)), (), CareerError.InvalidInput("Unknown athlete")))
  }
