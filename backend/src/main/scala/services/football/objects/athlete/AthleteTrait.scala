package services.football.objects

import io.circe.{Decoder, Encoder}

enum AthleteTrait:
  case CutsInside, Overlaps, HoldsPosition, RunsInBehind

object AthleteTrait:
  def toString(value: AthleteTrait): String = value.productPrefix
  def fromString(value: String): Either[String, AthleteTrait] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown AthleteTrait: $value")

  given Encoder[AthleteTrait] = Encoder.encodeString.contramap(toString)
  given Decoder[AthleteTrait] = Decoder.decodeString.emap(fromString)
