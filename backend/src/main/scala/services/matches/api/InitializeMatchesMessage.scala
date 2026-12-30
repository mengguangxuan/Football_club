package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.system.api.NoRequestMessage
import services.matches.tables.MatchVersionTable.MatchVersionTableInitializer
import services.matches.tables.MatchEngineStateTable.MatchEngineStateTableInitializer
import services.matches.tables.MatchReportTable.MatchReportTableInitializer
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTableInitializer

final case class InitializeMatchesMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    MatchPlaybackTableInitializer.initialize(connection) *>
      MatchVersionTableInitializer.initialize(connection) *>
      MatchEngineStateTableInitializer.initialize(connection) *> MatchReportTableInitializer.initialize(connection)
