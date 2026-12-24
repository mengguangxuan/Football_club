package services.tactics.objects

import io.circe.{Decoder, Encoder}

opaque type PlayerCount = Int

object PlayerCount:
  def from(value: Int): Either[String, PlayerCount] =
    Either.cond(value >= 0 && value <= 11, value, "Player count must be in [0, 11]")

  extension (id: PlayerCount) def value: Int = id

  given Encoder[PlayerCount] = Encoder.encodeInt
  given Decoder[PlayerCount] = Decoder.decodeInt
    .validate(_.value.isNumber, "Expected numeric PlayerCount").emap(from)
