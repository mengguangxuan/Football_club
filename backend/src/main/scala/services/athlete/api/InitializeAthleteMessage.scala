package services.athlete.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.tables.InitialRatingTable.InitialRatingTableInitializer
import services.system.api.NoRequestMessage
import services.athlete.tables.AthleteEffectTable.AthleteEffectTableInitializer
import services.athlete.tables.AthleteVersionTable.AthleteVersionTableInitializer

final case class InitializeAthleteMessage() extends NoRequestMessage[Unit]:
  def plan(connection: Connection): IO[Unit] =
    AthleteVersionTableInitializer.initialize(connection) *> AthleteEffectTableInitializer.initialize(connection) *>
      InitialRatingTableInitializer.initialize(connection)
