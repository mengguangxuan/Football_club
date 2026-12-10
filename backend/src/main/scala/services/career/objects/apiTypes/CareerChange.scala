package services.career.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.career.objects.{CareerEvent, CareerState}

final case class CareerChange(state: CareerState, events: Vector[CareerEvent])

object CareerChange:
  given Encoder[CareerChange] = deriveEncoder
  given Decoder[CareerChange] = deriveDecoder
