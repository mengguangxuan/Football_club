package services.tactics.objects

import io.circe.{Decoder, Encoder}

enum DefencePhase:
  case Transition, Settled

object DefencePhase:
  def toString(value: DefencePhase): String = value.productPrefix
  def fromString(value: String): Either[String, DefencePhase] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown DefencePhase: $value")

  given Encoder[DefencePhase] = Encoder.encodeString.contramap(toString)
  given Decoder[DefencePhase] = Decoder.decodeString.emap(fromString)
