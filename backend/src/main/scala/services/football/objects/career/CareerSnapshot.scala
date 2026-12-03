package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CareerSnapshot(revision: Long, events: Vector[CareerEvent], state: CareerState)

object CareerSnapshot:
  given Encoder[CareerSnapshot] = deriveEncoder
  given Decoder[CareerSnapshot] = deriveDecoder
