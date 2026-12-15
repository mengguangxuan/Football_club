package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Assist(pass: Timed[Pass], goal: Timed[Goal])

object Assist:
  given Encoder[Assist] = deriveEncoder
  given Decoder[Assist] = deriveDecoder
