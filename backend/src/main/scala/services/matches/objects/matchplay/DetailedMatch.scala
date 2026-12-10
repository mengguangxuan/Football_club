package services.matches.objects

import services.squad.objects.{Athlete, AthleteId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class DetailedMatch(
  clock: MatchClock,
  score: MatchResult,
  plans: Vector[MatchPlan],
  participants: Vector[Athlete],
  appearances: Set[AthleteId],
  substitutionsHome: Int,
  substitutionsAway: Int,
  events: Vector[MatchEvent],
  frames: Vector[MatchFrame],
  field: Option[MatchField] = None,
  simulation: Option[MatchSimulation] = None
)

object DetailedMatch:
  given Encoder[DetailedMatch] = deriveEncoder
  given Decoder[DetailedMatch] = deriveDecoder
