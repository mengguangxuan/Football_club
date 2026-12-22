package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder, JsonObject}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.matches.objects.{MatchId, MatchResult}
import services.squad.objects.TeamId

/** GRF owns statistics. Resolve (side, squadIndex) against the frozen registration,
  * never against the current lineup or the order of the appearance rows.
  */
final case class MatchReport(
  matchId: MatchId,
  schemaVersion: Int,
  rulesVersion: Int,
  build: String,
  revision: Long,
  score: MatchResult,
  halfTime: MatchResult,
  teamIds: Vector[TeamId],
  squads: Vector[Vector[AthleteId]],
  statistics: JsonObject
)

object MatchReport:
  private[matches] val schemaVersion = 9
  private[matches] val rulesVersion = 11

  given Encoder[MatchReport] = deriveEncoder
  given Decoder[MatchReport] = deriveDecoder[MatchReport].emap { r =>
    val ids = r.squads.flatten
    Either.cond(r.schemaVersion == schemaVersion && r.rulesVersion == rulesVersion &&
      r.build.nonEmpty && r.revision >= 0 && r.teamIds.size == 2 && r.teamIds.distinct == r.teamIds &&
      r.squads.size == 2 && r.squads.forall(_.nonEmpty) && ids.distinct == ids &&
      r.statistics.nonEmpty, r, "Invalid GRF report envelope")
  }
