package services.football.objects

import io.circe.{Decoder, Encoder}

final case class WorldId(value: String)

object WorldId:
  given Encoder[WorldId] = Encoder.encodeString.contramap(_.value)
  given Decoder[WorldId] = Decoder.decodeString.map(WorldId.apply)
