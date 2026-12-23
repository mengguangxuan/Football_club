package services.athlete.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.tables.InitialRatingTable.InitialRatingTableInitializer
import services.system.api.APIMessage
import services.athlete.tables.AthleteEffectTable.AthleteEffectTableInitializer
import services.athlete.tables.AthleteVersionTable.AthleteVersionTableInitializer

case object InitializeAthleteMessage extends APIMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    AthleteVersionTableInitializer.initialize(connection) *> AthleteEffectTableInitializer.initialize(connection) *>
      InitialRatingTableInitializer.initialize(connection)
