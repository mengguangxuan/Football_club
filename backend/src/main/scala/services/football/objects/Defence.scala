package services.football.objects

import io.circe.{Decoder, Encoder}

enum Defence:
  case HighPress, MidBlock, LowBlock

object Defence:
  def toString(value: Defence): String = value.productPrefix
  def fromString(value: String): Either[String, Defence] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown Defence: $value")

  given Encoder[Defence] = Encoder.encodeString.contramap(toString)
  given Decoder[Defence] = Decoder.decodeString.emap(fromString)
