package services.squad.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.api.HasPlayingMatchMessage
import services.squad.objects.{CoachAppointment, CoachControl, CoachId, TeamId}
import services.squad.tables.CoachAppointmentTable.CoachAppointmentTable
import services.squad.tables.CoachVersionTable.CoachVersionTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.SquadRules
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

final case class AppointRegisteredCoachMessage(write: WorldWrite, actor: String, teamId: TeamId,
    coachId: CoachId, control: CoachControl) extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj("teamId" -> teamId.asJson, "coachId" -> coachId.asJson, "control" -> control.asJson)
    (for
      _ <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      operation <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.AppointCoach, request).plan(connection))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => appoint(connection, op)
    yield receipt).value

  private def appoint(c: Connection, op: Operation.Pending): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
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
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      closed = current.map { (key, a) =>
        if a.startsAt == at.instant then (key, a, true)
        else (key, a.copy(endsAt = Some(at.instant)), false)
      }
      next = CoachAppointment(coachId, teamId, at.instant, None, control)
      _ <- EitherT.liftF(CoachAppointmentTable.append(c, step, closed :+ ((s"${step.at.revision}:0", next, false))))
      _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.CoachAppointed(teamId, coachId))).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
