package services.tactics.objects

import io.circe.{Decoder, Encoder}

enum RelativeSide:
  case Strong, Weak

object RelativeSide:
  def toString(value: RelativeSide): String = value.productPrefix
  def fromString(value: String): Either[String, RelativeSide] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown RelativeSide: $value")

  given Encoder[RelativeSide] = Encoder.encodeString.contramap(toString)
  given Decoder[RelativeSide] = Decoder.decodeString.emap(fromString)
