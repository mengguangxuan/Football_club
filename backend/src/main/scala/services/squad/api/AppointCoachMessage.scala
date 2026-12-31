package services.squad.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.dressingroom.api.{ClosePlayerRequestsMessage, PrepareTeamRelationshipsMessage}
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.HasPlayingMatchMessage
import services.squad.objects.{CoachAppointment, CoachControl, CoachId, TeamId}
import services.squad.tables.CoachAppointmentTable.CoachAppointmentTable
import services.squad.tables.CoachVersionTable.CoachVersionTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.SquadRules
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}

final case class AppointCoachMessage(write: WorldWrite, actor: String, teamId: TeamId,
    coachId: CoachId, control: CoachControl) extends TimelineWrite:
  protected def command = TimelineCommand.AppointCoach
  protected def operationKey = Json.obj("teamId" -> teamId.asJson, "coachId" -> coachId.asJson, "control" -> control.asJson)
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    for
      _ <- EitherT.fromOptionF(TeamVersionTable.getAt(c, at, teamId), CareerError.Missing("Unknown team"))
      _ <- EitherT.fromOptionF(CoachVersionTable.getAt(c, at, coachId), CareerError.Missing("Unknown coach"))
      playing <- EitherT.liftF(HasPlayingMatchMessage(at).plan(c))
      _ <- EitherT.cond[IO](!playing, (), CareerError.InvalidState("Finish the current match first"))
      team <- EitherT.liftF(CoachAppointmentTable.periods(c, at, Left(teamId)))
      coach <- EitherT.liftF(CoachAppointmentTable.periods(c, at, Right(coachId)))
      _ <- EitherT.fromEither[IO](SquadRules.checkAppointment(team.map(_._2), coach.map(_._2), teamId, at.instant))
      current = team.filter((_, a) => SquadRules.active(a.startsAt, a.endsAt, at.instant))
      _ <- EitherT.cond[IO](current.size <= 1 && !current.exists((_, a) => a.coachId == coachId && a.control == control),
        (), CareerError.InvalidState("Conflicting or unchanged appointment"))
      closed = current.map { (key, a) =>
        if a.startsAt == at.instant then (key, a, true)
        else (key, a.copy(endsAt = Some(at.instant)), false)
      }
      next = CoachAppointment(coachId, teamId, at.instant, None, control)
      _ <- EitherT.liftF(CoachAppointmentTable.append(c, step, closed :+ ((s"${step.at.revision}:0", next, false))))
      closedRequests <- EitherT(ClosePlayerRequestsMessage(step, teamId, None).plan(c))
      changes <- EitherT(PrepareTeamRelationshipsMessage(step, teamId, seed).plan(c))
    yield CareerEvent.CoachAppointed(teamId, coachId) +: (closedRequests ++ changes)

object AppointCoachMessage:
  given Encoder[AppointCoachMessage] = deriveEncoder
  given Decoder[AppointCoachMessage] = deriveDecoder
