package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class WorldTimeline(worldId: WorldId, frames: Vector[WorldFrame])

object WorldTimeline:
  given Encoder[WorldTimeline] = deriveEncoder
  given Decoder[WorldTimeline] = deriveDecoder
