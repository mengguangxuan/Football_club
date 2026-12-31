package services.squad.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.athlete.api.EvaluatePositionSuitabilityMessage
import services.athlete.objects.Position
import services.career.objects.CareerError
import services.matches.objects.LineupAssignment
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadDepth
import services.squad.utils.DepthRules
import services.system.api.APIMessage
import services.tactics.objects.Formation
import services.timeline.objects.ReadAt

final case class GetSquadDepthMessage(at: ReadAt, teamId: TeamId, formation: Formation,
    locked: Option[Vector[LineupAssignment]] = None) extends APIMessage[Either[CareerError, SquadDepth]]:
  def plan(connection: Connection): IO[Either[CareerError, SquadDepth]] =
    val slots = formation.slots
    val ids = slots.map(_.id).toSet
    val fixed = locked.getOrElse(Vector.empty)
    val valid = slots.size == 11 && ids.size == 11 && slots.count(_.position == Position.Goalkeeper) == 1 &&
      slots.forall(s => Vector(s.point.x, s.point.y).forall(n => n >= 0 && n <= 100))
    (for
      _ <- EitherT.cond[IO](valid, (), CareerError.InvalidInput("Expected a valid eleven-player formation"))
      loaded <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).withPlayers(connection))
      (squad, players) = loaded
      _ <- EitherT.cond[IO](fixed.map(_.slotId).distinct.size == fixed.size &&
        fixed.map(_.athleteId).distinct.size == fixed.size &&
        fixed.forall(p => ids(p.slotId) && squad.available(p.athleteId)), (),
        CareerError.InvalidInput("Invalid, duplicate or unavailable locked assignment"))
      fits <- EitherT.liftF(EvaluatePositionSuitabilityMessage(players, slots.map(_.position).toSet).plan(connection))
    yield DepthRules.assign(formation, fits, fixed)).value

object GetSquadDepthMessage:
  given Encoder[GetSquadDepthMessage] = deriveEncoder
  given Decoder[GetSquadDepthMessage] = deriveDecoder
