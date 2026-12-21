package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class PassConnection(receiver: AthleteId, count: Int)

object PassConnection:
  given Encoder[PassConnection] = deriveEncoder
  given Decoder[PassConnection] = deriveDecoder
