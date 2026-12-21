package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.competition.objects.SeasonId
import services.matches.objects.apiTypes.SeasonResult
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetSeasonResultsMessage(at: ReadAt, season: SeasonId) extends APIMessage[Vector[SeasonResult]]:
  def plan(connection: Connection): IO[Vector[SeasonResult]] =
    MatchVersionTable.finished(connection, at, season)
