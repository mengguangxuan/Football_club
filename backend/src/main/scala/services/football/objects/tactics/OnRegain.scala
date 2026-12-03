package services.football.objects

import io.circe.{Decoder, Encoder}

enum OnRegain:
  case Counter, Retain

object OnRegain:
  def toString(value: OnRegain): String = value.productPrefix
  def fromString(value: String): Either[String, OnRegain] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown OnRegain: $value")

  given Encoder[OnRegain] = Encoder.encodeString.contramap(toString)
  given Decoder[OnRegain] = Decoder.decodeString.emap(fromString)
