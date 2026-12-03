package services.football.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.football.objects.{WorldEvent, WorldId}

final case class WorldUpdate(worldId: WorldId, revision: Long, events: Vector[WorldEvent])

object WorldUpdate:
  given Encoder[WorldUpdate] = deriveEncoder
  given Decoder[WorldUpdate] = deriveDecoder
