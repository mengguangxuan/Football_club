package services.competition.tables.SeasonTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.competition.objects.{CompetitionSeason, SeasonId}
import services.timeline.objects.{ReadAt, WriteStep}

private[competition] object SeasonTable:
  private val insertSql = """
    INSERT INTO seasons(world_id, season_id, revision, payload) VALUES(?,?,?,?)
    ON CONFLICT(world_id,season_id) DO NOTHING
    """
  def insert(c: Connection, step: WriteStep, season: CompetitionSeason): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { stmt =>
      stmt.setString(1, step.at.worldId.value)
      stmt.setString(2, season.id.value)
      stmt.setLong(3, step.at.revision)
      stmt.setString(4, season.asJson.noSpaces)
      stmt.executeUpdate() == 1
    }
  }

  private val getSql = "SELECT payload FROM seasons WHERE world_id=? AND season_id=? AND revision<=?"
  def getAt(c: Connection, at: ReadAt, id: SeasonId): IO[Option[CompetitionSeason]] = IO.blocking {
    Using.resource(c.prepareStatement(getSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setString(2, id.value)
      stmt.setLong(3, at.revision)
      Using.resource(stmt.executeQuery()) { rows =>
        Option.when(rows.next())(decode[CompetitionSeason](rows.getString(1)).fold(throw _, identity))
      }
    }
  }

  private val listSql = """
    SELECT payload FROM seasons m WHERE world_id=? AND revision<=?
    ORDER BY season_id
    """
  def list(c: Connection, at: ReadAt): IO[Vector[CompetitionSeason]] = IO.blocking {
    Using.resource(c.prepareStatement(listSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        val items = Vector.newBuilder[CompetitionSeason]
        while rows.next() do items += decode[CompetitionSeason](rows.getString(1)).fold(throw _, identity)
        items.result()
      }
    }
  }
