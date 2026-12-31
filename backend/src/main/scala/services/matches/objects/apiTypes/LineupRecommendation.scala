package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.apiTypes.PositionSuitability
import services.matches.objects.Lineup
import services.tactics.objects.FormationPositionId

final case class LineupRecommendation(lineup: Lineup, starterFits: Vector[PositionSuitability],
    vacancies: Vector[FormationPositionId])

object LineupRecommendation:
  given Encoder[LineupRecommendation] = deriveEncoder
  given Decoder[LineupRecommendation] = deriveDecoder
