package services.matches.tables.MatchVersionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import services.timeline.objects.ReadAt

private[matches] object MatchVersionTable:
  private val playingSql = """
    SELECT 1 FROM match_versions m
    WHERE m.world_id=? AND m.state='Playing' AND m.revision=(
      SELECT MAX(v.revision) FROM match_versions v
      WHERE v.world_id=m.world_id AND v.match_id=m.match_id AND v.revision<=?
    ) LIMIT 1
    """
  def hasPlaying(c: Connection, at: ReadAt): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(playingSql)) { statement =>
      statement.setString(1, at.worldId.value)
      statement.setLong(2, at.revision)
      Using.resource(statement.executeQuery())(_.next())
    }
  }
