package services.football.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.football.objects.WorldId

final case class WorldWrite(worldId: WorldId, expectedRevision: Long, operationId: String)

object WorldWrite:
  given Encoder[WorldWrite] = deriveEncoder
  given Decoder[WorldWrite] = deriveDecoder
