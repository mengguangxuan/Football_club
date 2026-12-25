package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.AthleteId

final case class DistanceToBall(player: AthleteId, metres: Metres)

object DistanceToBall:
  given Encoder[DistanceToBall] = deriveEncoder
  given Decoder[DistanceToBall] = deriveDecoder[DistanceToBall]
