package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.objects.Tactic
import services.matches.tables.TacticTable.TacticTable
import services.matches.utils.TacticRules
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

/** Internal versioned-store command. Actor comes from the authenticated caller. */
final case class SaveRegisteredTacticMessage(write: WorldWrite, actor: String, teamId: TeamId, tactic: Tactic)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj("teamId" -> teamId.asJson, "tactic" -> tactic.asJson)
    (for
      _ <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      operation <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.SaveTactic, request).plan(connection))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => save(connection, op)
    yield receipt).value

  private def save(c: Connection, op: Operation.Pending): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
    for
      appointment <- EitherT(GetRegisteredCoachMessage(at, teamId, at.instant).plan(c))
      coach <- EitherT.fromOption[IO](appointment.filter(_.control == CoachControl.Player),
        CareerError.InvalidState("The player does not manage this team"))
      previous <- EitherT.liftF(TacticTable.read(c, at, tactic.id, None))
      _ <- EitherT.cond[IO](previous.forall(_._1 == teamId), (), CareerError.Conflict("Tactic belongs to another team"))
      _ <- EitherT.fromEither[IO](TacticRules.validate(tactic, previous.map(_._2)))
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      _ <- EitherT.liftF(TacticTable.append(c, step, teamId, Some(coach.coachId), tactic))
      _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.TacticSaved(tactic.id, tactic.version))).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
