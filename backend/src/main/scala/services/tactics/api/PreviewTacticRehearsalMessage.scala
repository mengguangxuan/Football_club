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
import services.tactics.utils.Rehearsal
import services.timeline.objects.ReadAt

final case class PreviewTacticRehearsalMessage(at: ReadAt, teamId: TeamId, board: Board, scene: Scene,
    focus: Option[RuleRef] = None) extends APIMessage[Either[CareerError, TacticRehearsal]]:
  def plan(c: Connection): IO[Either[CareerError, TacticRehearsal]] =
    PreviewBoardSituationMessage(at, teamId, board, scene).plan(c).map(_.flatMap(situation =>
      Rehearsal.prepare(board, focus).map(_.project(scene, situation))))

object PreviewTacticRehearsalMessage:
  given Encoder[PreviewTacticRehearsalMessage] = deriveEncoder
  given Decoder[PreviewTacticRehearsalMessage] = deriveDecoder
