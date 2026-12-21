package services.dressingroom.tables.RelationshipTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[dressingroom] object RelationshipTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS relationship_versions (
      world_id TEXT NOT NULL, team_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
      PRIMARY KEY(world_id,team_id,revision))
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(schema))
    ()
  }
