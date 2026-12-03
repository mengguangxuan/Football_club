package services.football.objects

import io.circe.{Decoder, Encoder}

final case class AthleteId(value: String)

object AthleteId:
  given Encoder[AthleteId] = Encoder.encodeString.contramap(_.value)
  given Decoder[AthleteId] = Decoder.decodeString.map(AthleteId.apply)
