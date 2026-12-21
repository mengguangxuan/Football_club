package services.matches.tables.TacticTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[matches] object TacticTableInitializer:
  private val schema = List(
    """CREATE TABLE IF NOT EXISTS tactic_versions(
       world_id TEXT NOT NULL, tactic_id TEXT NOT NULL, version INTEGER NOT NULL CHECK(version > 0),
       team_id TEXT NOT NULL, revision INTEGER NOT NULL CHECK(revision >= 0),
       coach_id TEXT, payload TEXT NOT NULL,
       PRIMARY KEY(world_id, tactic_id, version),
       UNIQUE(world_id, tactic_id, revision),
       CHECK(revision = 0 OR coach_id IS NOT NULL))""",
    """CREATE INDEX IF NOT EXISTS tactics_by_team
       ON tactic_versions(world_id, team_id, tactic_id, revision)""")
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement()) { q => schema.foreach(sql => q.executeUpdate(sql)) }
  }
