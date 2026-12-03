package services.football.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.football.objects.{CareerEvent, CareerId}

final case class WorldUpdate(worldId: CareerId, revision: Long, events: Vector[CareerEvent])

object WorldUpdate:
  given Encoder[WorldUpdate] = deriveEncoder
  given Decoder[WorldUpdate] = deriveDecoder
