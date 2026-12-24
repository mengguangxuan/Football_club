package services.tactics.objects

import io.circe.{Decoder, Encoder}

enum ScoreState:
  case Leading, Level, Trailing

object ScoreState:
  def toString(value: ScoreState): String = value.productPrefix
  def fromString(value: String): Either[String, ScoreState] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown ScoreState: $value")

  given Encoder[ScoreState] = Encoder.encodeString.contramap(toString)
  given Decoder[ScoreState] = Decoder.decodeString.emap(fromString)
