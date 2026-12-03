package services.football.objects

import io.circe.{Decoder, Encoder}

enum DefensiveBlock:
  case High, Mid, Low

object DefensiveBlock:
  def toString(value: DefensiveBlock): String = value.productPrefix
  def fromString(value: String): Either[String, DefensiveBlock] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown DefensiveBlock: $value")

  given Encoder[DefensiveBlock] = Encoder.encodeString.contramap(toString)
  given Decoder[DefensiveBlock] = Decoder.decodeString.emap(fromString)
