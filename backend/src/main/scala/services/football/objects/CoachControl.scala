package services.football.objects

import io.circe.{Decoder, Encoder}

enum CoachControl:
  case Player, Computer

object CoachControl:
  def toString(value: CoachControl): String = value.productPrefix
  def fromString(value: String): Either[String, CoachControl] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown CoachControl: $value")

  given Encoder[CoachControl] = Encoder.encodeString.contramap(toString)
  given Decoder[CoachControl] = Decoder.decodeString.emap(fromString)
