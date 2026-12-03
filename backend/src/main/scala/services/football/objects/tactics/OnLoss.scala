package services.football.objects

import io.circe.{Decoder, Encoder}

enum OnLoss:
  case CounterPress, Regroup

object OnLoss:
  def toString(value: OnLoss): String = value.productPrefix
  def fromString(value: String): Either[String, OnLoss] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown OnLoss: $value")

  given Encoder[OnLoss] = Encoder.encodeString.contramap(toString)
  given Decoder[OnLoss] = Decoder.decodeString.emap(fromString)
