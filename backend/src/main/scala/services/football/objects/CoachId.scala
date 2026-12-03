package services.football.objects

import io.circe.{Decoder, Encoder}

final case class CoachId(value: String)

object CoachId:
  given Encoder[CoachId] = Encoder.encodeString.contramap(_.value)
  given Decoder[CoachId] = Decoder.decodeString.map(CoachId.apply)
