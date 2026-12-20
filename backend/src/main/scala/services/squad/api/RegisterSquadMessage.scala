package services.squad.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.objects.CareerError
import services.squad.objects.{Coach, CoachAppointment, SquadMembership, Team}
import services.squad.tables.CoachAppointmentTable.CoachAppointmentTable
import services.squad.tables.CoachVersionTable.CoachVersionTable
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.RegistrationRules
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class RegisterSquadMessage(step: WriteStep, teams: Vector[Team], coaches: Vector[Coach],
    members: Vector[SquadMembership], appointments: Vector[CoachAppointment]) extends APIMessage[Either[CareerError, Unit]]:
  def plan(connection: Connection): IO[Either[CareerError, Unit]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(connection))
      _ <- EitherT.cond[IO](step.at.revision == 0, (), CareerError.InvalidState("Expected an opening revision"))
      _ <- EitherT.fromEither[IO](RegistrationRules.check(teams, coaches, members, appointments))
      _ <- EitherT(GetAthletesMessage(step.at, members.map(_.athleteId).toSet).plan(connection))
      _ <- EitherT.liftF(TeamVersionTable.append(connection, step, teams))
      _ <- EitherT.liftF(CoachVersionTable.append(connection, step, coaches))
      _ <- EitherT.liftF(SquadMembershipTable.append(connection, step, members.zipWithIndex.map((m, i) => (s"0:$i", m, false))))
      _ <- EitherT.liftF(CoachAppointmentTable.append(connection, step, appointments.zipWithIndex.map((a, i) => (s"0:$i", a, false))))
    yield ()).value
