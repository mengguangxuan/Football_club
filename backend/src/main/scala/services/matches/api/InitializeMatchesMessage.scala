package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.matches.tables.MatchReplayTable.MatchReplayTableInitializer
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTableInitializer
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTableInitializer
import services.matches.tables.MatchReportTable.MatchReportTableInitializer

case object InitializeMatchesMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    MatchReplayTableInitializer.initialize(connection) *>
    MatchPlaybackTableInitializer.initialize(connection) *>
    MatchEngineStateTableInitializer.initialize(connection) *>
    MatchReportTableInitializer.initialize(connection)
