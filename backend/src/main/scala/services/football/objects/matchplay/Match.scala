package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Match(
  id: MatchId,
  seasonId: SeasonId,
  home: TeamId,
  away: TeamId,
  kickoff: java.time.Instant,
  state: MatchState
)

object Match:
  given Encoder[Match] = deriveEncoder
  given Decoder[Match] = deriveDecoder
