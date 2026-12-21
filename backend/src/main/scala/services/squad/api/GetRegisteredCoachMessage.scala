package services.squad.api

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import services.career.objects.CareerError
import services.squad.objects.{CoachAppointment, TeamId}
import services.squad.tables.CoachAppointmentTable.CoachAppointmentTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.SquadRules
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** A team may have no coach. Authority checks need neither the roster nor player conditions. */
final case class GetRegisteredCoachMessage(at: ReadAt, teamId: TeamId, effectiveAt: Instant)
    extends APIMessage[Either[CareerError, Option[CoachAppointment]]]:
  def plan(connection: Connection): IO[Either[CareerError, Option[CoachAppointment]]] =
    TeamVersionTable.getAt(connection, at, teamId).flatMap {
      case None => IO.pure(Left(CareerError.Missing("Unknown team")))
      case Some(_) => CoachAppointmentTable.periods(connection, at, Left(teamId)).map { periods =>
        Right(periods.iterator.map(_._2).find(a => SquadRules.active(a.startsAt, a.endsAt, effectiveAt)))
      }
    }
