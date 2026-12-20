package services.squad.tables.CoachAppointmentTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[squad] object CoachAppointmentTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS coach_appointments(
        world_id TEXT NOT NULL, period_id TEXT NOT NULL, revision INTEGER NOT NULL,
        team_id TEXT NOT NULL, coach_id TEXT NOT NULL, cancelled INTEGER NOT NULL CHECK(cancelled IN (0,1)),
        payload TEXT NOT NULL, PRIMARY KEY(world_id, period_id, revision)
      )
      """,
    """
      CREATE INDEX IF NOT EXISTS coach_appointments_by_team ON coach_appointments(world_id,team_id,revision)
      """,
    """
      CREATE INDEX IF NOT EXISTS coach_appointments_by_person ON coach_appointments(world_id,coach_id,revision)
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
