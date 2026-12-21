package services.competition.api

import cats.effect.IO
import java.sql.Connection
import services.competition.tables.SeasonTable.SeasonTableInitializer
import services.system.api.APIMessage

case object InitializeCompetitionMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] = SeasonTableInitializer.initialize(connection)
