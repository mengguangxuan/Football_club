package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.{MatchId, MatchResult}
import services.squad.objects.TeamId

final case class SeasonResult(matchId: MatchId, home: TeamId, away: TeamId, result: MatchResult)

object SeasonResult:
  given Encoder[SeasonResult] = deriveEncoder
  given Decoder[SeasonResult] = deriveDecoder
