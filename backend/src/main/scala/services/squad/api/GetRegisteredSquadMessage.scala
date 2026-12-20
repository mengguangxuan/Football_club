package services.squad.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.athlete.api.GetAvailableAthletesMessage
import services.career.objects.CareerError
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.squad.tables.CoachAppointmentTable.CoachAppointmentTable
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.SquadRules
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetRegisteredSquadMessage(at: ReadAt, teamId: TeamId, effectiveAt: Instant)
    extends APIMessage[Either[CareerError, SquadAt]]:
  def plan(connection: Connection): IO[Either[CareerError, SquadAt]] =
    (for
      _ <- EitherT.fromOptionF(TeamVersionTable.getAt(connection, at, teamId), CareerError.Missing("Unknown team"))
      periods <- EitherT.liftF(SquadMembershipTable.periods(connection, at, Left(teamId)))
      members = periods.map(_._2).filter(m => SquadRules.active(m.startsAt, m.endsAt, effectiveAt)).map(_.athleteId).toSet
      available <- EitherT(GetAvailableAthletesMessage(at, members, effectiveAt).plan(connection))
      appointments <- EitherT.liftF(CoachAppointmentTable.periods(connection, at, Left(teamId)))
      coach = appointments.map(_._2).find(a => SquadRules.active(a.startsAt, a.endsAt, effectiveAt))
    yield SquadAt(coach, members, available)).value
