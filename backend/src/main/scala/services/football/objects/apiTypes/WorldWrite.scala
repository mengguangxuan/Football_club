package services.football.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.football.objects.CareerId

final case class WorldWrite(worldId: CareerId, expectedRevision: Long, operationId: String)

object WorldWrite:
  given Encoder[WorldWrite] = deriveEncoder
  given Decoder[WorldWrite] = deriveDecoder
