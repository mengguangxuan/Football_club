package services.timeline.tables.TimelineHeadTable

import cats.effect.IO
import java.sql.Connection
import java.time.Instant
import scala.util.Using
import services.career.objects.CareerId
import services.timeline.objects.ReadAt

private[timeline] object TimelineHeadTable:
  private val insertSql = "INSERT INTO timeline_head(world_id,revision,world_second,world_nano) VALUES (?,-1,?,?)"
  def create(c: Connection, id: CareerId, start: Instant): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      q.setString(1, id.value)
      q.setLong(2, start.getEpochSecond)
      q.setInt(3, start.getNano)
      require(q.executeUpdate() == 1)
    }
  }

  private val currentSql = "SELECT revision,world_second,world_nano FROM timeline_head WHERE world_id=?"
  def current(c: Connection, id: CareerId): IO[Option[ReadAt]] = IO.blocking {
    Using.resource(c.prepareStatement(currentSql)) { q =>
      q.setString(1, id.value)
      Using.resource(q.executeQuery()) { rows =>
        Option.when(rows.next())(ReadAt(id, rows.getLong(1), Instant.ofEpochSecond(rows.getLong(2), rows.getInt(3))))
      }
    }
  }

  private val advanceSql = """
    UPDATE timeline_head SET revision=revision+1, world_second=?, world_nano=?
    WHERE world_id=? AND revision=? AND (world_second,world_nano) <= (?,?)
    """
  def advance(c: Connection, before: ReadAt, instant: Instant): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(advanceSql)) { q =>
      q.setLong(1, instant.getEpochSecond)
      q.setInt(2, instant.getNano)
      q.setString(3, before.worldId.value)
      q.setLong(4, before.revision)
      q.setLong(5, instant.getEpochSecond)
      q.setInt(6, instant.getNano)
      q.executeUpdate() == 1
    }
  }
