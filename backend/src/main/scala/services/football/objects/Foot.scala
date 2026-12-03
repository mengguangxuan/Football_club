package services.football.objects

import io.circe.{Decoder, Encoder}

enum Foot:
  case Left, Right, Both

object Foot:
  def toString(value: Foot): String = value.productPrefix
  def fromString(value: String): Either[String, Foot] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown Foot: $value")

  given Encoder[Foot] = Encoder.encodeString.contramap(toString)
  given Decoder[Foot] = Decoder.decodeString.emap(fromString)
