package services.matches.tables.MatchReportTable

import cats.effect.IO
import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.career.objects.CareerId
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.MatchReport

private[matches] object MatchReportTable:
  private val insertSql = """
    INSERT INTO football_match_reports(world_id, match_id, revision, build, rules_version, native_report, report)
    VALUES (?, ?, ?, ?, ?, ?, ?)
    """
  private val readSql = "SELECT report FROM football_match_reports WHERE world_id = ? AND match_id = ? AND revision <= ?"

  def insert(connection: Connection, world: CareerId, fixture: MatchId, revision: Long,
      build: String, native: Json, report: MatchReport): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(insertSql)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      statement.setLong(3, revision)
      statement.setString(4, build)
      statement.setInt(5, native.hcursor.get[Int]("rulesVersion").fold(throw _, identity))
      statement.setString(6, native.noSpaces)
      statement.setString(7, report.asJson.noSpaces)
      require(statement.executeUpdate() == 1)
    }
  }

  def read(connection: Connection, world: CareerId, fixture: MatchId, revision: Long = Long.MaxValue): IO[Option[MatchReport]] = IO.blocking {
    Using.resource(connection.prepareStatement(readSql)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      statement.setLong(3, revision)
      Using.resource(statement.executeQuery()) { rows =>
        Option.when(rows.next())(decode[MatchReport](rows.getString(1)).fold(throw _, identity))
      }
    }
  }
