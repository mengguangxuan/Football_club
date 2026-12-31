package services.timeline.tables.RevisionTable

import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import java.time.Instant
import scala.util.Using
import services.career.objects.CareerId
import services.timeline.objects.{ReadAt, WriteStep}

private[timeline] object RevisionTable:
  private val insertSql = """
    INSERT INTO timeline_revisions(world_id,revision,world_second,world_nano,operation_id) VALUES (?,?,?,?,?)
    """
  def insert(c: Connection, step: WriteStep): IO[Unit] = IO.blocking {
    val at = step.at
    Using.resource(c.prepareStatement(insertSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      q.setLong(3, at.instant.getEpochSecond)
      q.setInt(4, at.instant.getNano)
      q.setString(5, step.operation.write.operationId)
      require(q.executeUpdate() == 1)
    }
  }

  private val pageSql = """
    SELECT revision,world_second,world_nano,operation_id FROM timeline_revisions
    WHERE world_id=? AND revision>? AND revision<=? ORDER BY revision LIMIT ?
    """
  def page(c: Connection, world: CareerId, after: Long, through: Long, limit: Int): IO[Vector[(ReadAt, String)]] =
    IO.blocking {
      Using.resource(c.prepareStatement(pageSql)) { q =>
        q.setString(1, world.value)
        q.setLong(2, after)
        q.setLong(3, through)
        q.setInt(4, limit)
        Using.resource(q.executeQuery()) { rows =>
          val result = Vector.newBuilder[(ReadAt, String)]
          while rows.next() do
            val at = ReadAt(world, rows.getLong(1), Instant.ofEpochSecond(rows.getLong(2), rows.getInt(3)))
            result += at -> rows.getString(4)
          result.result()
        }
      }
    }

  private val selectedSql = """
    SELECT revision,world_second,world_nano FROM timeline_revisions
    WHERE world_id=? AND revision<=? AND revision IN (SELECT value FROM json_each(?)) ORDER BY revision
    """
  def selected(c: Connection, at: ReadAt, revisions: Set[Long]): IO[Vector[ReadAt]] = IO.blocking {
    Using.resource(c.prepareStatement(selectedSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      q.setString(3, revisions.asJson.noSpaces)
      Using.resource(q.executeQuery()) { rows =>
        val times = Vector.newBuilder[ReadAt]
        while rows.next() do
          times += ReadAt(at.worldId, rows.getLong(1), Instant.ofEpochSecond(rows.getLong(2), rows.getInt(3)))
        times.result()
      }
    }
  }

  private val timeSql = """
    SELECT revision,world_second,world_nano FROM timeline_revisions
    WHERE world_id=? AND (world_second,world_nano) <= (?,?)
    ORDER BY world_second DESC, world_nano DESC, revision DESC LIMIT 1
    """
  def atTime(c: Connection, world: CareerId, time: Instant): IO[Option[ReadAt]] = IO.blocking {
    Using.resource(c.prepareStatement(timeSql)) { q =>
      q.setString(1, world.value)
      q.setLong(2, time.getEpochSecond)
      q.setInt(3, time.getNano)
      Using.resource(q.executeQuery()) { rows =>
        Option.when(rows.next())(ReadAt(world, rows.getLong(1), Instant.ofEpochSecond(rows.getLong(2), rows.getInt(3))))
      }
    }
  }
