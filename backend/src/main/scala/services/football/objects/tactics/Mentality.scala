package services.football.objects

import io.circe.{Decoder, Encoder}

enum Mentality:
  case Cautious, Balanced, Attacking

object Mentality:
  given Encoder[Mentality] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[Mentality] = Decoder.decodeString.emap { value =>
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Unknown mentality: $value")
  }
