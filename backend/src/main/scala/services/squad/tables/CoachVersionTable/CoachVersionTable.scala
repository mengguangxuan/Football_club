package services.squad.tables.CoachVersionTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.squad.objects.{Coach, CoachId}
import services.timeline.objects.{ReadAt, WriteStep}

private[squad] object CoachVersionTable:
  private val insertSql = "INSERT INTO coach_versions(world_id,coach_id,revision,payload) VALUES (?,?,?,?)"
  def append(c: Connection, step: WriteStep, entries: Vector[Coach]): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      entries.foreach { entry =>
        q.setString(1, step.at.worldId.value)
        q.setString(2, entry.id.value)
        q.setLong(3, step.at.revision)
        q.setString(4, entry.asJson.noSpaces)
        q.addBatch()
      }
      q.executeBatch()
      ()
    }
  }

  private val readSql = """
    SELECT payload FROM coach_versions WHERE world_id=? AND coach_id=? AND revision<=?
    ORDER BY revision DESC LIMIT 1
    """
  def getAt(c: Connection, at: ReadAt, id: CoachId): IO[Option[Coach]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setString(2, id.value)
      q.setLong(3, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        Option.when(rows.next())(decode[Coach](rows.getString(1)).fold(throw _, identity))
      }
    }
  }

  private val listSql = """
    SELECT payload FROM coach_versions m WHERE world_id=? AND revision=(
      SELECT MAX(revision) FROM coach_versions v WHERE v.world_id=m.world_id AND v.coach_id=m.coach_id AND revision<=?)
    ORDER BY coach_id
    """
  def list(c: Connection, at: ReadAt): IO[Vector[Coach]] = IO.blocking {
    Using.resource(c.prepareStatement(listSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        val items = Vector.newBuilder[Coach]
        while rows.next() do items += decode[Coach](rows.getString(1)).fold(throw _, identity)
        items.result()
      }
    }
  }
