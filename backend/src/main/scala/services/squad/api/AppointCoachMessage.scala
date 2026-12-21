package services.squad.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.squad.objects.{CoachAppointment, CoachControl, CoachId, TeamId}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.squad.utils.SquadRules
import services.matches.api.HasPlayingMatchMessage
import services.timeline.objects.ReadAt
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class AppointCoachMessage(
  write: WorldWrite,
  teamId: TeamId,
  coachId: CoachId,
  control: CoachControl
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      val teamPeriods = state.appointments.filter(_.teamId == teamId)
      val coachPeriods = state.appointments.filter(_.coachId == coachId)
      HasPlayingMatchMessage(ReadAt(write.worldId, write.expectedRevision, state.at)).plan(connection).map { playing =>
        for
          _ <- Either.cond(state.teams.exists(_.id == teamId) && state.coaches.exists(_.id == coachId), (),
            CareerError.InvalidInput("Unknown team or coach"))
          _ <- SquadRules.checkAppointment(teamPeriods, coachPeriods, teamId, state.at)
          _ <- Either.cond(!playing, (),
            CareerError.InvalidInput("Appointments require a calendar break"))
        yield
          val previous = state.appointments.flatMap { a =>
            if a.teamId != teamId || !SquadRules.active(a.startsAt, a.endsAt, state.at) then Some(a)
            else Option.when(a.startsAt.isBefore(state.at))(a.copy(endsAt = Some(state.at)))
          }
          val next = state.copy(appointments = previous :+ CoachAppointment(coachId, teamId, state.at, None, control))
          Vector(CareerChange(next, Vector(CareerEvent.CoachAppointed(teamId, coachId))))
      }
    }

object AppointCoachMessage:
  given Encoder[AppointCoachMessage] = deriveEncoder
  given Decoder[AppointCoachMessage] = deriveDecoder
