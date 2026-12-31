package services.athlete.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.athlete.objects.{Athlete, Attribute, Position}
import services.athlete.objects.Attribute.*
import services.athlete.objects.apiTypes.PositionSuitability
import services.system.api.APIMessage

/** Evaluate an already loaded roster. Missing proficiency and a recorded zero stay distinct. */
final case class EvaluatePositionSuitabilityMessage(players: Vector[Athlete], positions: Set[Position])
    extends APIMessage[Vector[PositionSuitability]]:
  def plan(connection: Connection): IO[Vector[PositionSuitability]] = IO.delay {
    val roles = positions.toVector.sortBy(_.ordinal).map(position => position -> attributes(position))
    players.sortBy(_.id.value).flatMap { player =>
      val levels = player.profile.positions.map(p => p.position -> p.proficiency).toMap
      roles.map { (position, keys) =>
        val level = levels.get(position)
        val values = keys.map(key => key -> key.read(player.attributes))
        val mean = values.map(_._2.toDouble).sum / values.size
        val score = level.map(p => if p == 0 then 0 else math.round(p * 0.7 + mean * 30).toInt)
        PositionSuitability(player.id, position, level, values, score)
      }
    }
  }

  private def attributes(position: Position): Vector[Attribute] = position match
    case Position.Goalkeeper => Vector(Reaction, Agility, Calmness)
    case Position.CentreBack => Vector(DefensivePositioning, StandingTackle, Header)
    case Position.FullBack => Vector(StandingTackle, Velocity, Stamina)
    case Position.DefensiveMidfield => Vector(DefensivePositioning, StandingTackle, ShortPass)
    case Position.CentralMidfield => Vector(ShortPass, Vision, BallControl)
    case Position.AttackingMidfield => Vector(Vision, BallControl, ShortPass)
    case Position.Winger => Vector(Acceleration, Dribbling, HighPass)
    case Position.Striker => Vector(Shot, OffensivePositioning, Calmness)

object EvaluatePositionSuitabilityMessage:
  given Encoder[EvaluatePositionSuitabilityMessage] = deriveEncoder
  given Decoder[EvaluatePositionSuitabilityMessage] = deriveDecoder
