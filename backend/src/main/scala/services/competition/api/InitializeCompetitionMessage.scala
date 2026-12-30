package services.competition.api

import cats.effect.IO
import java.sql.Connection
import services.competition.tables.SeasonTable.SeasonTableInitializer
import services.system.api.NoRequestMessage

final case class InitializeCompetitionMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] = SeasonTableInitializer.initialize(connection)
