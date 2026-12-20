package services.squad.tables.SquadMembershipTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[squad] object SquadMembershipTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS squad_memberships(
        world_id TEXT NOT NULL, period_id TEXT NOT NULL, revision INTEGER NOT NULL,
        team_id TEXT NOT NULL, athlete_id TEXT NOT NULL, cancelled INTEGER NOT NULL CHECK(cancelled IN (0,1)),
        payload TEXT NOT NULL, PRIMARY KEY(world_id, period_id, revision)
      )
      """,
    """
      CREATE INDEX IF NOT EXISTS squad_memberships_by_team ON squad_memberships(world_id,team_id,revision)
      """,
    """
      CREATE INDEX IF NOT EXISTS squad_memberships_by_person ON squad_memberships(world_id,athlete_id,revision)
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
