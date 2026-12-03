package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchPlan(
  teamId: TeamId,
  coach: Option[CoachAppointment],
  effectiveAt: MatchClock,
  tactic: Tactic,
  lineup: Lineup
)

object MatchPlan:
  given Encoder[MatchPlan] = deriveEncoder
  given Decoder[MatchPlan] = deriveDecoder
