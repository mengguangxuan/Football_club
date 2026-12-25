package services.tactics.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.objects.CareerError
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.tactics.utils.{BoardRules, TacticRules}
import services.timeline.objects.ReadAt

final case class PreviewBoardSituationMessage(at: ReadAt, teamId: TeamId, board: Board, scene: Scene)
    extends APIMessage[Either[CareerError, SituationPreview]]:
  def plan(c: Connection): IO[Either[CareerError, SituationPreview]] =
    val draft = board.draft
    val hypothetical = Tactic(TacticId("board"), 1, draft.formation, draft.instructions, draft.entries)
    (for
      squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      _ <- EitherT.cond[IO](squad.coach.exists(_.control == CoachControl.Player), (),
        CareerError.InvalidState("The player does not manage this team"))
      _ <- EitherT.fromEither[IO](BoardRules.validate(draft.formation, board.assignments, squad.members))
      _ <- EitherT.fromEither[IO](BoardRules.checkScene(board, scene))
      ready <- EitherT.fromEither[IO](TacticRules.review(hypothetical, None, Some(squad.members)) match
        case r: TacticReview.Ready => Right(r)
        case TacticReview.Rejected(errors) => Left(CareerError.InvalidInput(errors.head.toString)))
      people <- EitherT(GetAthletesMessage(at, board.assignments.map(_.athleteId).toSet).plan(c))
    yield BoardRules.preview(at, board, scene, people, ready)).value

object PreviewBoardSituationMessage:
  given Encoder[PreviewBoardSituationMessage] = deriveEncoder
  given Decoder[PreviewBoardSituationMessage] = deriveDecoder
