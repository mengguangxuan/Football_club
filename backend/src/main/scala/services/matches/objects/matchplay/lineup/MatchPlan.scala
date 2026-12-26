package services.matches.objects

import services.tactics.objects.Tactic
import services.squad.objects.{CoachAppointment, ShirtNumber, TeamId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchPlan(
  teamId: TeamId,
  coach: Option[CoachAppointment],
  tactic: Tactic,
  lineup: Lineup,
  shirtNumbers: Option[Vector[ShirtNumber]] = None
)

object MatchPlan:
  given Encoder[MatchPlan] = deriveEncoder
  given Decoder[MatchPlan] = deriveDecoder
