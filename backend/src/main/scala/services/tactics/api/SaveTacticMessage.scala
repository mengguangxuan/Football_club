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
import services.tactics.objects.apiTypes.{TacticProposal, TacticReview}
import services.tactics.tables.TacticTable.TacticTable
import services.squad.objects.TeamId
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}

final case class SaveTacticMessage(write: WorldWrite, actor: String, teamId: TeamId, proposal: TacticProposal)
    extends TimelineWrite:
  protected def command = TimelineCommand.SaveTactic
  protected def operationKey = Json.obj("teamId" -> teamId.asJson, "proposal" -> proposal.asJson)
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    for
      checked <- EitherT(PreviewTacticMessage(step.base, teamId, proposal).checked(c))
      (coach, preview) = checked
      tactic <- EitherT.fromEither[IO](preview.review match
        case TacticReview.Rejected(errors) => Left(CareerError.InvalidInput(errors.head.toString))
        case TacticReview.Ready(candidate, _, _, _) => Right(candidate))
      _ <- EitherT.liftF(TacticTable.append(c, step, teamId, Some(coach), tactic))
    yield Vector(CareerEvent.TacticSaved(tactic.id, tactic.version))

object SaveTacticMessage:
  given Encoder[SaveTacticMessage] = deriveEncoder
  given Decoder[SaveTacticMessage] = deriveDecoder
