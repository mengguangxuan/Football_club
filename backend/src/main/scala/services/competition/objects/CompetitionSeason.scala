package services.competition.objects

import services.squad.objects.TeamId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CompetitionSeason(
  id: SeasonId,
  name: String,
  startsAt: java.time.Instant,
  endsAt: java.time.Instant,
  teams: Set[TeamId],
  points: PointsRule,
  initialStandings: Option[Vector[Standing]] = None
)

object CompetitionSeason:
  given Encoder[CompetitionSeason] = deriveEncoder[CompetitionSeason].mapJsonObject { fields =>
    if fields("initialStandings").exists(_.isNull) then fields.remove("initialStandings") else fields
  }
  given Decoder[CompetitionSeason] = deriveDecoder
