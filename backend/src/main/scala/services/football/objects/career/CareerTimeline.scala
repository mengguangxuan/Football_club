package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CareerTimeline(worldId: CareerId, frames: Vector[CareerSnapshot])

object CareerTimeline:
  given Encoder[CareerTimeline] = deriveEncoder
  given Decoder[CareerTimeline] = deriveDecoder
