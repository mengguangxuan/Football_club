package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class DefenceWhen(
  phase: Option[DefencePhase] = None, self: OffBallFilter = OffBallFilter())

object DefenceWhen:
  given Encoder[DefenceWhen] = deriveEncoder
  given Decoder[DefenceWhen] = deriveDecoder[DefenceWhen]
    .validate(TacticDecoding.fields("phase", "self"), "Unknown DefenceWhen field")
