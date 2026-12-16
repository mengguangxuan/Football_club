package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class HighPressSamples(
  opponentPasses: Int,
  interceptions: Int,
  fouls: Int
)

object HighPressSamples:
  given Encoder[HighPressSamples] = deriveEncoder
  given Decoder[HighPressSamples] = deriveDecoder
