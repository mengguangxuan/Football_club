package services.tactics.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.tactics.objects.RuleRef
import services.tactics.objects.apiTypes.*
import services.tactics.utils.{BoardContext, Rehearsal}
import services.timeline.objects.ReadAt

final case class FindTriggerExampleMessage(at: ReadAt, teamId: TeamId, board: Board, focus: Option[RuleRef] = None)
    extends APIMessage[Either[CareerError, TriggerExample]]:
  def plan(c: Connection): IO[Either[CareerError, TriggerExample]] =
    BoardContext.load(c, at, teamId, board).map(_.flatMap(ctx =>
      Rehearsal.prepare(board, focus).map(_.example(ctx))))

object FindTriggerExampleMessage:
  given Encoder[FindTriggerExampleMessage] = deriveEncoder
  given Decoder[FindTriggerExampleMessage] = deriveDecoder
