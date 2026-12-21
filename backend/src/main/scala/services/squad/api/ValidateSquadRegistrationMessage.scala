package services.squad.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.squad.objects.{Coach, CoachAppointment, SquadMembership, Team}
import services.squad.utils.{RegistrationRules, SquadRules}
import java.time.Instant
import services.system.api.APIMessage

/** Validate an imported roster before any athlete records have been stored. */
final case class ValidateSquadRegistrationMessage(teams: Vector[Team], coaches: Vector[Coach],
    members: Vector[SquadMembership], appointments: Vector[CoachAppointment], athletes: Set[AthleteId], at: Instant)
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] = IO.delay {
    for
      _ <- RegistrationRules.check(teams, coaches, members, appointments)
      _ <- Either.cond(members.forall(m => athletes(m.athleteId)), (), CareerError.InvalidInput("Unknown athlete"))
      active = members.filter(m => SquadRules.active(m.startsAt, m.endsAt, at)).groupBy(_.teamId)
      _ <- Either.cond(teams.forall(t => active.get(t.id).exists(_.map(_.athleteId).distinct.size >= 11)), (),
        CareerError.InvalidInput("Opening requires a usable roster for every team"))
    yield ()
  }
