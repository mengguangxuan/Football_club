package services.tactics.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.objects.CareerError
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{CoachControl, CoachId, TeamId}
import services.system.api.APIMessage
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.tactics.tables.TacticTable.TacticTable
import services.tactics.utils.TacticRules
import services.timeline.objects.ReadAt

final case class PreviewTacticMessage(at: ReadAt, teamId: TeamId, proposal: TacticProposal)
    extends APIMessage[Either[CareerError, TacticPreview]]:
  def plan(c: Connection): IO[Either[CareerError, TacticPreview]] =
    checked(c).map(_.map(_._2))

  private[tactics] def checked(c: Connection): IO[Either[CareerError, (CoachId, TacticPreview)]] =
    val (id, base, draft) = proposal match
      case TacticProposal.Create(id, d) => (id, None, d)
      case TacticProposal.Revise(id, version, d) => (id, Some(version), d)
    val candidate = Tactic(id, base.fold(1)(_ + 1), draft.formation, draft.instructions, draft.entries)
    (for
      squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      coach <- EitherT.fromOption[IO](squad.coach.filter(_.control == CoachControl.Player),
        CareerError.InvalidState("The player does not manage this team"))
      previous <- EitherT.liftF(TacticTable.read(c, at, id, None))
      _ <- EitherT.cond[IO](previous.forall(_._1 == teamId) && previous.map(_._2.version) == base,
        (), CareerError.Conflict("Tactic ID occupied or base version changed"))
      outside = TacticRules.playerIds(draft.entries) -- squad.members
      missing <- EitherT.liftF(if outside.isEmpty then IO.pure(Vector.empty)
        else GetAthletesMessage(at, outside).plan(c).map {
          case Left(_) => outside.toVector.sortBy(_.value)
          case Right(_) => Vector.empty
        })
    yield coach.coachId -> TacticPreview(at, TacticRules.review(candidate, previous.map(_._2), Some(squad.members), missing))).value

object PreviewTacticMessage:
  given Encoder[PreviewTacticMessage] = deriveEncoder
  given Decoder[PreviewTacticMessage] = deriveDecoder
