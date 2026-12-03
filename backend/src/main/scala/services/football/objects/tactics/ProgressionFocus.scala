package services.football.objects

import io.circe.{Decoder, Encoder}

enum ProgressionFocus:
  case Balanced, Left, Centre, Right, Flanks

object ProgressionFocus:
  def toString(value: ProgressionFocus): String = value.productPrefix
  def fromString(value: String): Either[String, ProgressionFocus] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown ProgressionFocus: $value")

  given Encoder[ProgressionFocus] = Encoder.encodeString.contramap(toString)
  given Decoder[ProgressionFocus] = Decoder.decodeString.emap(fromString)
