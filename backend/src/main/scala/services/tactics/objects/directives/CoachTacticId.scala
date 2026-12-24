package services.tactics.objects

import io.circe.{Decoder, Encoder}

opaque type CoachTacticId = String

object CoachTacticId:
  def from(raw: String): Either[String, CoachTacticId] =
    Either.cond(raw.trim.nonEmpty, raw, "Blank coaching entry ID")
  extension (id: CoachTacticId) def value: String = id
  given Encoder[CoachTacticId] = Encoder.encodeString.contramap(_.value)
  given Decoder[CoachTacticId] = Decoder.decodeString.emap(from)
