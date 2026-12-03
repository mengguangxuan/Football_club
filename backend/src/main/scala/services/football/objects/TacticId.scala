package services.football.objects

import io.circe.{Decoder, Encoder}

final case class TacticId(value: String)

object TacticId:
  given Encoder[TacticId] = Encoder.encodeString.contramap(_.value)
  given Decoder[TacticId] = Decoder.decodeString.map(TacticId.apply)
