package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchResult(homeGoals: Int, awayGoals: Int)

object MatchResult:
  given Encoder[MatchResult] = deriveEncoder
  given Decoder[MatchResult] = deriveDecoder
