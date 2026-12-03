package services.football.objects

import io.circe.{Decoder, Encoder}

enum Duty:
  case Hold, Support, Overlap, Cover, RunBehind

object Duty:
  def toString(value: Duty): String = value.productPrefix
  def fromString(value: String): Either[String, Duty] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown Duty: $value")

  given Encoder[Duty] = Encoder.encodeString.contramap(toString)
  given Decoder[Duty] = Decoder.decodeString.emap(fromString)
