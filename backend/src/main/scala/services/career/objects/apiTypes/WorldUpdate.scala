package services.career.objects.apiTypes

import services.career.objects.{CareerEvent, CareerId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class WorldUpdate(worldId: CareerId, revision: Long, events: Vector[CareerEvent])

object WorldUpdate:
  given Encoder[WorldUpdate] = deriveEncoder
  given Decoder[WorldUpdate] = deriveDecoder
