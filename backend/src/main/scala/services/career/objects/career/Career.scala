package services.career.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Career(id: CareerId, ownerId: String, seed: Long, openingId: Option[String], formatVersion: Int)

object Career:
  given Encoder[Career] = deriveEncoder
  given Decoder[Career] = deriveDecoder
