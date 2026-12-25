package services.tactics.objects

import io.circe.{Decoder, Encoder}

enum RunKind:
  case Overlap, DropDeep, RunInBehind

object RunKind:
  def toString(value: RunKind): String = value.productPrefix
  def fromString(value: String): Either[String, RunKind] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown RunKind: $value")

  given Encoder[RunKind] = Encoder.encodeString.contramap(toString)
  given Decoder[RunKind] = Decoder.decodeString.emap(fromString)
