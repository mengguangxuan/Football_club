package services.career.tables.CareerTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[career] object CareerTableInitializer:
  private val schema = List(
    """
      CREATE TABLE IF NOT EXISTS football_careers (
        world_id TEXT PRIMARY KEY NOT NULL,
        owner_id TEXT NOT NULL UNIQUE,
        seed INTEGER NOT NULL,
        opening_id TEXT,
        format_version INTEGER NOT NULL CHECK(format_version > 0)
      )
      """
  )
  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      val old = Using.resource(statement.executeQuery(
        "SELECT 1 FROM sqlite_master WHERE type='table' AND name='football_world_frames'"))(_.next())
      if old && Using.resource(statement.executeQuery("SELECT 1 FROM football_world_frames LIMIT 1"))(_.next()) then
        throw new IllegalStateException("此数据库包含已停用的世界快照。请保留原库，用旧版本读取，并将 FOOTBALL_DB_PATH 指向新库。")
      schema.foreach(sql => statement.executeUpdate(sql))
    }
  }
