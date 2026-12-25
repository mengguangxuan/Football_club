package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum EvaluationStatus:
  case Matched, Missed, Unknown

object EvaluationStatus:
  given Encoder[EvaluationStatus] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[EvaluationStatus] = Decoder.decodeString.emap(s =>
    values.find(_.productPrefix == s).toRight("Unknown EvaluationStatus"))
