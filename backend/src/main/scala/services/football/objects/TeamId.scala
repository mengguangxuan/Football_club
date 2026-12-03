package services.football.objects

import io.circe.{Decoder, Encoder}

final case class TeamId(value: String)

object TeamId:
  given Encoder[TeamId] = Encoder.encodeString.contramap(_.value)
  given Decoder[TeamId] = Decoder.decodeString.map(TeamId.apply)
