package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.AthleteId

enum OwnHolder:
  case Player(id: AthleteId)
  case InFlight
  case Unknown

object OwnHolder:
  given Encoder[OwnHolder] = deriveEncoder
  given Decoder[OwnHolder] = deriveDecoder[OwnHolder]
    .validate(TacticDecoding.branch("Player" -> Set("id"), "InFlight" -> Set.empty, "Unknown" -> Set.empty),
      "Invalid ball holder")
