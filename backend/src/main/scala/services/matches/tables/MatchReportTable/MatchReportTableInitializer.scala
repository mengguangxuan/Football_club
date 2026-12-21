package services.matches.tables.MatchReportTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[matches] object MatchReportTableInitializer:
  private val sql = """
    CREATE TABLE IF NOT EXISTS football_match_reports (
      world_id TEXT NOT NULL, match_id TEXT NOT NULL, revision INTEGER NOT NULL,
      build TEXT NOT NULL, rules_version INTEGER NOT NULL,
      report TEXT NOT NULL,
      PRIMARY KEY (world_id, match_id)
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      statement.executeUpdate(sql)
      val previous = Using.resource(statement.executeQuery(
        "SELECT 1 FROM pragma_table_info('football_match_reports') WHERE name='native_report'"))(_.next())
      if previous then
        if Using.resource(statement.executeQuery("SELECT 1 FROM football_match_reports LIMIT 1"))(_.next()) then
          throw new IllegalStateException("此库包含旧版双份比赛报告。请保留原库用原版本读取，另设 FOOTBALL_DB_PATH 开新档。")
        statement.executeUpdate("ALTER TABLE football_match_reports DROP COLUMN native_report")
    }
    ()
  }
