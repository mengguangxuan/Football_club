package services.athlete.objects

import io.circe.{Decoder, Encoder}

opaque type Rating = Float

object Rating:
  def from(value: Float): Either[String, Rating] =
    Either.cond(value.isFinite && value >= 0.01f && value <= 1f, value, "Rating must be in [0.01, 1]")

  extension (id: Rating) def value: Float = id

  given Encoder[Rating] = Encoder.encodeFloat
  given Decoder[Rating] = Decoder.decodeFloat
    .validate(_.value.isNumber, "Expected numeric Rating").emap(from)
