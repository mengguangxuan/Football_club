package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.{AthleteId, Attribute, Rating}

final case class Shortfall(player: AthleteId, attribute: Attribute, required: Rating, actual: Rating)

object Shortfall:
  given Encoder[Shortfall] = deriveEncoder
  given Decoder[Shortfall] = deriveDecoder[Shortfall]
