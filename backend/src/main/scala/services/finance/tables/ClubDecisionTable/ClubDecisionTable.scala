package services.finance.tables.ClubDecisionTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.finance.objects.ClubDecision
import services.timeline.objects.ReadAt

private[finance] object ClubDecisionTable:
  private val listSql = """
    SELECT payload FROM club_decisions
    WHERE world_id=? AND revision<=? AND season=? ORDER BY revision DESC
    """
  def list(c: Connection, at: ReadAt, year: Int): IO[Vector[ClubDecision]] = IO.blocking {
    Using.resource(c.prepareStatement(listSql)) { st =>
      st.setString(1, at.worldId.value)
      st.setLong(2, at.revision)
      st.setInt(3, year)
      Using.resource(st.executeQuery()) { rs =>
        val rows = Vector.newBuilder[ClubDecision]
        while rs.next() do rows += decode[ClubDecision](rs.getString(1)).fold(throw _, identity)
        rows.result()
      }
    }
  }

  private val appendSql = """
    INSERT INTO club_decisions(world_id,revision,season,payload)
    VALUES(?,?,?,?)
    """
  def append(c: Connection, at: ReadAt, year: Int, decision: ClubDecision): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(appendSql)) { st =>
      st.setString(1, at.worldId.value)
      st.setLong(2, at.revision)
      st.setInt(3, year)
      st.setString(4, decision.asJson.noSpaces)
      require(st.executeUpdate() == 1)
    }
  }
