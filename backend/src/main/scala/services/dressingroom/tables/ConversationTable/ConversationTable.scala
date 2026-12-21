package services.dressingroom.tables.ConversationTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.dressingroom.objects.CoachConversation
import services.squad.objects.TeamId
import services.timeline.objects.{ReadAt, WriteStep}

private[dressingroom] object ConversationTable:
  private val insertSql = "INSERT INTO coach_conversations(world_id,team_id,revision,payload) VALUES(?,?,?,?)"
  def append(c: Connection, step: WriteStep, item: CoachConversation): IO[Unit] = IO.blocking {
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
    SELECT payload FROM coach_conversations WHERE world_id=? AND revision<=? AND team_id=? ORDER BY revision
    """
  def read(c: Connection, at: ReadAt, team: TeamId): IO[Vector[CoachConversation]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      q.setString(3, team.value)
      Using.resource(q.executeQuery()) { rows =>
        val result = Vector.newBuilder[CoachConversation]
        while rows.next() do result += decode[CoachConversation](rows.getString(1)).fold(throw _, identity)
        result.result()
      }
    }
  }
