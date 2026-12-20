package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.*
import services.matches.utils.RecordedMatch
import services.matches.objects.apiTypes.{MatchReport, TeamPossessionStats}

final case class GetMatchReportMessage(worldId: CareerId, matchId: MatchId) extends MatchQuery[MatchReport]:
  override protected def fromReport(report: services.matches.objects.apiTypes.MatchReport) = Some(report)
  override protected def summaryOnly: MatchReport = MatchReport(Vector.empty, Vector.empty)

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[MatchReport] =
    for
      players <- GetPlayerMatchStatsMessage(worldId, matchId).plan(connection, recording)
      teams <- GetTeamMatchStatsMessage(worldId, matchId).plan(connection, recording)
      periods <- GetPossessionsMessage(worldId, matchId).plan(connection, recording)
    yield
      val possession = teams.flatMap { team =>
        team.losses.map { losses =>
          val owned = periods.filter(_.teamId == team.teamId)
          TeamPossessionStats(team.teamId, owned.size, owned.map(p => p.endStep - p.startStep).sum, losses.size)
        }
      }
      MatchReport(players, possession, teams)

object GetMatchReportMessage:
  given Encoder[GetMatchReportMessage] = deriveEncoder
  given Decoder[GetMatchReportMessage] = deriveDecoder
