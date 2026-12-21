package services.squad.tables.TeamVersionTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.squad.objects.{Team, TeamId}
import services.timeline.objects.{ReadAt, WriteStep}

private[squad] object TeamVersionTable:
  private val insertSql = "INSERT INTO team_versions(world_id,team_id,revision,payload) VALUES (?,?,?,?)"
  def append(c: Connection, step: WriteStep, entries: Vector[Team]): IO[Unit] = IO.blocking {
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
    SELECT payload FROM team_versions WHERE world_id=? AND team_id=? AND revision<=?
    ORDER BY revision DESC LIMIT 1
    """
  def getAt(c: Connection, at: ReadAt, id: TeamId): IO[Option[Team]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setString(2, id.value)
      q.setLong(3, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        Option.when(rows.next())(decode[Team](rows.getString(1)).fold(throw _, identity))
      }
    }
  }

  private val registeredSql = """
    SELECT COUNT(DISTINCT team_id) FROM team_versions
    WHERE world_id=? AND revision<=? AND team_id IN (SELECT value FROM json_each(?))
    """
  def registered(c: Connection, at: ReadAt, teams: Set[TeamId]): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(registeredSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setLong(2, at.revision)
      stmt.setString(3, teams.asJson.noSpaces)
      Using.resource(stmt.executeQuery())(rows => rows.next() && rows.getInt(1) == teams.size)
    }
  }

  private val listSql = """
    SELECT payload FROM team_versions m WHERE world_id=? AND revision=(
      SELECT MAX(revision) FROM team_versions v WHERE v.world_id=m.world_id AND v.team_id=m.team_id AND revision<=?)
    ORDER BY team_id
    """
  def list(c: Connection, at: ReadAt): IO[Vector[Team]] = IO.blocking {
    Using.resource(c.prepareStatement(listSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        val items = Vector.newBuilder[Team]
        while rows.next() do items += decode[Team](rows.getString(1)).fold(throw _, identity)
        items.result()
      }
    }
  }
