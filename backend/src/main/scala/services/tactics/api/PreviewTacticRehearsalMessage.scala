package services.tactics.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.tactics.objects.{FormationPoint, RuleRef}
import services.tactics.objects.apiTypes.*
import services.tactics.utils.{BoardRules, Rehearsal}
import services.timeline.objects.ReadAt

final case class PreviewTacticRehearsalMessage(at: ReadAt, teamId: TeamId, board: Board, scene: Scene,
    focus: Option[RuleRef] = None, opponentBall: Option[FormationPoint] = None)
    extends APIMessage[Either[CareerError, TacticRehearsal]]:
  def plan(c: Connection): IO[Either[CareerError, TacticRehearsal]] =
    PreviewBoardSituationMessage(at, teamId, board, scene).plan(c).map(_.flatMap { situation =>
      val valid = opponentBall.forall { p =>
        val confirmed = scene.possession match
          case PossessionCase.Theirs(_, Some(true)) => true
          case _ => false
        confirmed && p.x >= 0 && p.x <= 100 && p.y >= 0 && p.y <= 100 &&
          scene.ballLane.forall(_ == BoardRules.laneOf(p))
      }
      if !valid then Left(CareerError.InvalidInput("Opponent ball must be on the pitch in the confirmed holder's lane"))
      else Rehearsal.prepare(board, focus).map(_.project(scene, situation, opponentBall))
    })

object PreviewTacticRehearsalMessage:
  given Encoder[PreviewTacticRehearsalMessage] = deriveEncoder
  given Decoder[PreviewTacticRehearsalMessage] = deriveDecoder
