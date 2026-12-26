package services.tactics.utils

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.athlete.objects.Athlete
import services.career.objects.CareerError
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{CoachControl, TeamId}
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.timeline.objects.ReadAt

/** Prepare once per read, including when comparing many hypothetical scenes. */
private[tactics] final case class BoardContext(at: ReadAt, board: Board, people: Vector[Athlete], ready: TacticReview.Ready):
  def evaluate(scene: Scene): SituationPreview = BoardRules.preview(at, board, scene, people, ready)

private[tactics] object BoardContext:
  def load(c: Connection, at: ReadAt, teamId: TeamId, board: Board): IO[Either[CareerError, BoardContext]] =
    val draft = board.draft
    val hypothetical = Tactic(TacticId("board"), 1, draft.formation, draft.instructions, draft.entries)
    (for
      squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      _ <- EitherT.cond[IO](squad.coach.exists(_.control == CoachControl.Player), (),
        CareerError.InvalidState("The player does not manage this team"))
      _ <- EitherT.fromEither[IO](BoardRules.validate(draft.formation, board.assignments, squad.members))
      ready <- EitherT.fromEither[IO](TacticRules.review(hypothetical, None, Some(squad.members)) match
        case r: TacticReview.Ready => Right(r)
        case TacticReview.Rejected(errors) => Left(CareerError.InvalidInput(errors.head.toString)))
      people <- EitherT(GetAthletesMessage(at, board.assignments.map(_.athleteId).toSet).plan(c))
    yield BoardContext(at, board, people, ready)).value
