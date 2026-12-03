package services.football.objects

import io.circe.{Decoder, Encoder}

enum Position:
  case Goalkeeper, CentreBack, FullBack, DefensiveMidfield, CentralMidfield, AttackingMidfield, Winger, Striker

object Position:
  def toString(value: Position): String = value.productPrefix
  def fromString(value: String): Either[String, Position] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown Position: $value")

  given Encoder[Position] = Encoder.encodeString.contramap(toString)
  given Decoder[Position] = Decoder.decodeString.emap(fromString)
