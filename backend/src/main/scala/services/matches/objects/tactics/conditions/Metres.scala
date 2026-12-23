package services.matches.objects

import io.circe.{Decoder, Encoder}

opaque type Metres = Double

object Metres:
  def from(value: Double): Either[String, Metres] =
    Either.cond(value.isFinite && value >= 0, value, "Distance must be finite and non-negative")

  extension (id: Metres) def value: Double = id

  given Encoder[Metres] = Encoder.encodeDouble
  given Decoder[Metres] = Decoder.decodeDouble
    .validate(_.value.isNumber, "Expected numeric Metres").emap(from)
