package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*

final case class Scene(score: Option[ScoreState], possession: PossessionCase,
  ballLane: Option[BallLane], distances: Vector[DistanceToBall])

object Scene:
  given Encoder[Scene] = deriveEncoder
  given Decoder[Scene] = deriveDecoder[Scene]
    .validate(TacticDecoding.fields("score", "possession", "ballLane", "distances"), "Unexpected scene field")
