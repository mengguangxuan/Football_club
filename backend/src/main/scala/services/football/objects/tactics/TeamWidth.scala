package services.football.objects

import io.circe.{Decoder, Encoder}

enum TeamWidth:
  case Narrow, Standard, Wide

object TeamWidth:
  given Encoder[TeamWidth] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[TeamWidth] = Decoder.decodeString.emap { value =>
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Unknown team width: $value")
  }
