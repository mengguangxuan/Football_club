package services.career.objects.apiTypes

import services.career.objects.CareerId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class WorldWrite(worldId: CareerId, expectedRevision: Long, operationId: String)

object WorldWrite:
  given Encoder[WorldWrite] = deriveEncoder
  given Decoder[WorldWrite] = deriveDecoder
