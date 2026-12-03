package services.football.objects

import io.circe.{Decoder, Encoder}

final case class MatchId(value: String)

object MatchId:
  given Encoder[MatchId] = Encoder.encodeString.contramap(_.value)
  given Decoder[MatchId] = Decoder.decodeString.map(MatchId.apply)
