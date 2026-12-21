package services.competition.objects

import io.circe.{Decoder, Encoder}

final case class SeasonId(value: String)

object SeasonId:
  given Encoder[SeasonId] = Encoder.encodeString.contramap(_.value)
  given Decoder[SeasonId] = Decoder.decodeString.map(SeasonId.apply)
