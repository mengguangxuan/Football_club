package services.dressingroom.tables.TeamMeetingTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.dressingroom.objects.TeamMeeting
import services.squad.objects.TeamId
import services.timeline.objects.{ReadAt, WriteStep}

private[dressingroom] object TeamMeetingTable:
  private val insertSql = "INSERT INTO team_meetings(world_id,team_id,revision,payload) VALUES(?,?,?,?)"
  def append(c: Connection, step: WriteStep, item: TeamMeeting): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      q.setString(1, step.at.worldId.value)
      q.setString(2, item.coach.teamId.value)
      q.setLong(3, step.at.revision)
      q.setString(4, item.asJson.noSpaces)
      q.executeUpdate()
      ()
    }
  }

  private val readSql = """
    SELECT payload FROM team_meetings WHERE world_id=? AND revision<=? AND team_id=? ORDER BY revision DESC
    """
  def read(c: Connection, at: ReadAt, team: TeamId): IO[Vector[TeamMeeting]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      q.setString(3, team.value)
      Using.resource(q.executeQuery()) { rows =>
        val result = Vector.newBuilder[TeamMeeting]
        while rows.next() do result += decode[TeamMeeting](rows.getString(1)).fold(throw _, identity)
        result.result()
      }
    }
  }
