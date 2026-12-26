package services.tactics.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.tactics.objects.apiTypes.*
import services.tactics.utils.{BoardContext, BoardRules}
import services.timeline.objects.ReadAt

final case class PreviewBoardSituationMessage(at: ReadAt, teamId: TeamId, board: Board, scene: Scene)
    extends APIMessage[Either[CareerError, SituationPreview]]:
  def plan(c: Connection): IO[Either[CareerError, SituationPreview]] =
    BoardContext.load(c, at, teamId, board).map(_.flatMap(ctx =>
      BoardRules.checkScene(board, scene).map(_ => ctx.evaluate(scene))))

object PreviewBoardSituationMessage:
  given Encoder[PreviewBoardSituationMessage] = deriveEncoder
  given Decoder[PreviewBoardSituationMessage] = deriveDecoder
