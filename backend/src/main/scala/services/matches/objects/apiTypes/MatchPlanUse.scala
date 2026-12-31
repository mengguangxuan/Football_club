package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant
import services.matches.objects.MatchId
import services.squad.objects.TeamId

final case class MatchPlanUse(matchId: MatchId, kickoff: Instant, home: TeamId, away: TeamId, usage: PlanUsage)

object MatchPlanUse:
  given Encoder[MatchPlanUse] = deriveEncoder
  given Decoder[MatchPlanUse] = deriveDecoder
