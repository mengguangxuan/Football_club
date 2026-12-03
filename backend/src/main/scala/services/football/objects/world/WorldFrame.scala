package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class WorldFrame(revision: Long, events: Vector[WorldEvent], state: WorldState)

object WorldFrame:
  given Encoder[WorldFrame] = deriveEncoder
  given Decoder[WorldFrame] = deriveDecoder
