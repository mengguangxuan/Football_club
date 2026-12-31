package services.dressingroom.tables.PlayerRequestTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.dressingroom.objects.PlayerRequest
import services.squad.objects.TeamId
import services.timeline.objects.{ReadAt, WriteStep}

private[dressingroom] object PlayerRequestTable:
  private val insertSql = "INSERT INTO player_requests(world_id,team_id,request_id,revision,payload) VALUES(?,?,?,?,?)"
  def append(c: Connection, step: WriteStep, changes: Vector[PlayerRequest]): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      changes.foreach { request =>
        q.setString(1, step.at.worldId.value)
        q.setString(2, request.coach.teamId.value)
        q.setString(3, request.id)
        q.setLong(4, step.at.revision)
        q.setString(5, request.asJson.noSpaces)
        q.addBatch()
      }
      q.executeBatch()
      ()
    }
  }

  private val readSql = """
    SELECT payload FROM (
      SELECT payload,revision,request_id,
        row_number() OVER (PARTITION BY request_id ORDER BY revision DESC) AS rank
      FROM player_requests WHERE world_id=? AND team_id=? AND revision<=?
    ) WHERE rank=1 ORDER BY revision DESC,request_id
    """
  def read(c: Connection, at: ReadAt, team: TeamId): IO[Vector[PlayerRequest]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setString(2, team.value)
      q.setLong(3, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        val result = Vector.newBuilder[PlayerRequest]
        while rows.next() do result += decode[PlayerRequest](rows.getString(1)).fold(throw _, identity)
        result.result()
      }
    }
  }
