package services.matches.objects

import services.matches.objects.TimelineFactCodec.given

import services.athlete.objects.{Athlete, AthleteId}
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
  events: Vector[Timed[TimelineFact]],
  frames: Vector[MatchFrame],
  simulation: Option[MatchSimulation] = None,
  shotTrackingComplete: Option[Boolean] = None,
  contactTrackingComplete: Option[Boolean] = None,
  manager: Option[ManagerProgress] = None
)

object DetailedMatch:
  given Encoder[DetailedMatch] = deriveEncoder
  given Decoder[DetailedMatch] = deriveDecoder
