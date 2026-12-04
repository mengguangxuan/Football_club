package services.football.objects

import io.circe.{Decoder, Encoder}

enum BoardAmbition:
  case AvoidRelegation, MidTable, ChallengeForTitle

object BoardAmbition:
  def toString(value: BoardAmbition): String = value.productPrefix
  def fromString(value: String): Either[String, BoardAmbition] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Unknown board ambition: $value")

  given Encoder[BoardAmbition] = Encoder.encodeString.contramap(toString)
  given Decoder[BoardAmbition] = Decoder.decodeString.emap(fromString)
