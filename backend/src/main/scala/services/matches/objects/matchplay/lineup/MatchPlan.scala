package services.matches.objects

import services.tactics.objects.Tactic
import services.squad.objects.{CoachAppointment, TeamId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchPlan(
  teamId: TeamId,
  coach: Option[CoachAppointment],
  tactic: Tactic,
  lineup: Lineup
)

object MatchPlan:
  given Encoder[MatchPlan] = deriveEncoder
  given Decoder[MatchPlan] = deriveDecoder
