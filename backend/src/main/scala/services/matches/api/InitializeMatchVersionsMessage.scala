package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.APIMessage
import services.matches.tables.MatchVersionTable.MatchVersionTableInitializer
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTableInitializer
import services.matches.tables.MatchReportTable.MatchReportTableInitializer
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTableInitializer
import services.matches.tables.TacticTable.TacticTableInitializer

case object InitializeMatchVersionsMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    MatchPlaybackTableInitializer.initialize(connection) *>
      MatchVersionTableInitializer.initialize(connection) *> TacticTableInitializer.initialize(connection) *>
      MatchEngineStateTableInitializer.initialize(connection) *> MatchReportTableInitializer.initialize(connection)
