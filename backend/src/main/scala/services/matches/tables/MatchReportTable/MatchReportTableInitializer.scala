package services.matches.tables.MatchReportTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object MatchReportTableInitializer:
  private val sql = """
    CREATE TABLE IF NOT EXISTS football_match_reports (
      world_id TEXT NOT NULL, match_id TEXT NOT NULL, revision INTEGER NOT NULL,
      build TEXT NOT NULL, rules_version INTEGER NOT NULL,
      native_report TEXT NOT NULL, report TEXT NOT NULL,
      PRIMARY KEY (world_id, match_id)
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement())(_.executeUpdate(sql))
    ()
  }
