package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class RunLimit(group: Target, kind: RunKind, maximum: PlayerCount)

object RunLimit:
  given Encoder[RunLimit] = deriveEncoder
  given Decoder[RunLimit] = deriveDecoder[RunLimit]
    .validate(TacticDecoding.fields("group", "kind", "maximum"), "Unknown RunLimit field")
