package services.football.objects

import io.circe.{Decoder, Encoder}

enum PassingStyle:
  case Short, Mixed, Direct

object PassingStyle:
  def toString(value: PassingStyle): String = value.productPrefix
  def fromString(value: String): Either[String, PassingStyle] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown PassingStyle: $value")

  given Encoder[PassingStyle] = Encoder.encodeString.contramap(toString)
  given Decoder[PassingStyle] = Decoder.decodeString.emap(fromString)
