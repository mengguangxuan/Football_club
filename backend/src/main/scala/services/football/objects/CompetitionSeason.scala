package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CompetitionSeason(
  id: SeasonId,
  name: String,
  startsAt: java.time.Instant,
  endsAt: java.time.Instant,
  teams: Set[TeamId],
  points: PointsRule
)

object CompetitionSeason:
  given Encoder[CompetitionSeason] = deriveEncoder
  given Decoder[CompetitionSeason] = deriveDecoder
