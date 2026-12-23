package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class SupportWhen(
  phase: Option[AttackPhase] = None,
  self: OffBallFilter = OffBallFilter(),
  carrier: Option[CarrierFilter] = None)

object SupportWhen:
  given Encoder[SupportWhen] = deriveEncoder
  given Decoder[SupportWhen] = deriveDecoder[SupportWhen]
    .validate(TacticDecoding.fields("phase", "self", "carrier"), "Unknown SupportWhen field")
