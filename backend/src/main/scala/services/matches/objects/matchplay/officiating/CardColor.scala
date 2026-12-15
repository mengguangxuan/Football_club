package services.matches.objects

import io.circe.{Decoder, Encoder}

enum CardColor:
  case Yellow, Red

object CardColor:
  given Encoder[CardColor] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[CardColor] = Decoder.decodeString.emap { name =>
    CardColor.values.find(_.productPrefix == name).toRight(s"Unknown CardColor: $name")
  }
