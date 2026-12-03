package services.football.objects

import io.circe.{Decoder, Encoder}

enum TransitionStyle:
  case Counter, Retain

object TransitionStyle:
  def toString(value: TransitionStyle): String = value.productPrefix
  def fromString(value: String): Either[String, TransitionStyle] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown TransitionStyle: $value")

  given Encoder[TransitionStyle] = Encoder.encodeString.contramap(toString)
  given Decoder[TransitionStyle] = Decoder.decodeString.emap(fromString)
