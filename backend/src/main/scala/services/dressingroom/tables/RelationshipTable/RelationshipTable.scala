package services.dressingroom.tables.RelationshipTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.dressingroom.objects.Relationship
import services.squad.objects.TeamId
import services.timeline.objects.{ReadAt, WriteStep}

private[dressingroom] object RelationshipTable:
  private val insertSql = "INSERT INTO relationship_versions(world_id,team_id,revision,payload) VALUES(?,?,?,?)"
  def append(c: Connection, step: WriteStep, team: TeamId, items: Vector[Relationship]): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      q.setString(1, step.at.worldId.value)
      q.setString(2, team.value)
      q.setLong(3, step.at.revision)
      q.setString(4, items.asJson.noSpaces)
      q.executeUpdate()
      ()
    }
  }

  private val readSql = """
    SELECT payload FROM relationship_versions WHERE world_id=? AND revision<=? AND team_id=? ORDER BY revision DESC LIMIT 1
    """
  def read(c: Connection, at: ReadAt, team: TeamId): IO[Vector[Relationship]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      q.setString(3, team.value)
      Using.resource(q.executeQuery()) { rows =>
        val result = Vector.newBuilder[Relationship]
        while rows.next() do result ++= decode[Vector[Relationship]](rows.getString(1)).fold(throw _, identity)
        result.result()
      }
    }
  }
