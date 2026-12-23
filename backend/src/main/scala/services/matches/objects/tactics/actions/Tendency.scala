package services.matches.objects

import io.circe.{Decoder, Encoder}

enum Tendency:
  case Rarely, Balanced, Often

object Tendency:
  def toString(value: Tendency): String = value.productPrefix
  def fromString(value: String): Either[String, Tendency] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown Tendency: $value")

  given Encoder[Tendency] = Encoder.encodeString.contramap(toString)
  given Decoder[Tendency] = Decoder.decodeString.emap(fromString)
