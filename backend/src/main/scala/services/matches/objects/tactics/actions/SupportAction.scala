package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum SupportAction:
  case Run(kind: RunKind)
  case StayWide

object SupportAction:
  given Encoder[SupportAction] = deriveEncoder
  given Decoder[SupportAction] = deriveDecoder[SupportAction]
    .validate(TacticDecoding.branch("Run" -> Set("kind"), "StayWide" -> Set.empty),
      "Expected one support action")
