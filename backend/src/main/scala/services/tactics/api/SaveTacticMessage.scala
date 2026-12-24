package services.tactics.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.tactics.objects.Tactic
import services.tactics.tables.TacticTable.TacticTable
import services.tactics.utils.TacticRules
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}

final case class SaveTacticMessage(write: WorldWrite, actor: String, teamId: TeamId, tactic: Tactic)
    extends TimelineWrite:
  protected def command = TimelineCommand.SaveTactic
  protected def operationKey = Json.obj("teamId" -> teamId.asJson, "tactic" -> tactic.asJson)
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    for
      appointment <- EitherT(GetRegisteredCoachMessage(at, teamId, at.instant).plan(c))
      coach <- EitherT.fromOption[IO](appointment.filter(_.control == CoachControl.Player),
        CareerError.InvalidState("The player does not manage this team"))
      previous <- EitherT.liftF(TacticTable.read(c, at, tactic.id, None))
      _ <- EitherT.cond[IO](previous.forall(_._1 == teamId), (), CareerError.Conflict("Tactic belongs to another team"))
      _ <- EitherT.fromEither[IO](TacticRules.validate(tactic, previous.map(_._2)))
      _ <- EitherT.liftF(TacticTable.append(c, step, teamId, Some(coach.coachId), tactic))
    yield Vector(CareerEvent.TacticSaved(tactic.id, tactic.version))

object SaveTacticMessage:
  given Encoder[SaveTacticMessage] = deriveEncoder
  given Decoder[SaveTacticMessage] = deriveDecoder
