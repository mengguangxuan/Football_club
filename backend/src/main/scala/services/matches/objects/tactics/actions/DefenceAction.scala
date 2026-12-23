package services.matches.objects

import io.circe.{Decoder, Encoder}

enum DefenceAction:
  case Press

object DefenceAction:
  def toString(value: DefenceAction): String = value.productPrefix
  def fromString(value: String): Either[String, DefenceAction] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown DefenceAction: $value")

  given Encoder[DefenceAction] = Encoder.encodeString.contramap(toString)
  given Decoder[DefenceAction] = Decoder.decodeString.emap(fromString)
