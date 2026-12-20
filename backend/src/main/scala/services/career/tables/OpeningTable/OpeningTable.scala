package services.career.tables.OpeningTable

import services.career.objects.ImportedOpening
import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import java.time.Instant
import scala.util.Using

object OpeningTable:
  private val insertSql = """
    INSERT INTO imported_openings (id, league, imported_at, payload)
    VALUES (?, 'PremierLeague', ?, ?) ON CONFLICT(id) DO NOTHING
    """

  def insert(connection: Connection, opening: ImportedOpening): IO[Boolean] = IO.blocking {
    Using.resource(connection.prepareStatement(insertSql)) { statement =>
      statement.setString(1, opening.id)
      statement.setLong(2, Instant.now().getEpochSecond)
      statement.setString(3, opening.asJson.mapObject(_.add("attributesVersion", "grf22-v1".asJson)).noSpaces)
      statement.executeUpdate() == 1
    }
  }

  private val latestSql = """
    SELECT payload FROM imported_openings WHERE league = 'PremierLeague'
      AND json_extract(payload, '$.attributesVersion') = 'grf22-v1'
    ORDER BY imported_at DESC, id DESC LIMIT 1
    """

  def latestPremierLeague(connection: Connection): IO[Option[ImportedOpening]] = IO.blocking {
    Using.resource(connection.prepareStatement(latestSql)) { statement =>
      Using.resource(statement.executeQuery()) { rows =>
        Option.when(rows.next())(decode[ImportedOpening](rows.getString(1)).fold(error => throw error, identity))
      }
    }
  }
