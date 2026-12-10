package services.dressingroom.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.deriveDecoder

enum RivalryFocus:
  case Possession, TacticalRole, PlayingTime, SetPieceDuty, Leadership

object RivalryFocus:
  def toString(value: RivalryFocus): String = value.productPrefix
  def fromString(value: String): Either[String, RivalryFocus] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Invalid RivalryFocus: $value")

  given Encoder[RivalryFocus] = Encoder.encodeString.contramap(toString)
  given Decoder[RivalryFocus] = Decoder.decodeString.emap(fromString).or(deriveDecoder[RivalryFocus])
