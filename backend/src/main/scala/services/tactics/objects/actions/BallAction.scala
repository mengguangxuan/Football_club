package services.tactics.objects

import io.circe.{Decoder, Encoder}

enum BallAction:
  case Cross, SwitchPlay, Dribble, ThroughBall

object BallAction:
  def toString(value: BallAction): String = value.productPrefix
  def fromString(value: String): Either[String, BallAction] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown BallAction: $value")

  given Encoder[BallAction] = Encoder.encodeString.contramap(toString)
  given Decoder[BallAction] = Decoder.decodeString.emap(fromString)
