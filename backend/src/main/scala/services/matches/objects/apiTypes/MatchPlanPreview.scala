package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.matches.objects.{MatchId, MatchSelection}
import services.timeline.objects.ReadAt
import services.squad.objects.TeamId

final case class MatchPlanPreview(at: ReadAt, matchId: MatchId, teamId: TeamId,
  selection: MatchSelection, assignments: Vector[TargetAssignment])

object MatchPlanPreview:
  given Encoder[MatchPlanPreview] = deriveEncoder
  given Decoder[MatchPlanPreview] = deriveDecoder[MatchPlanPreview]
