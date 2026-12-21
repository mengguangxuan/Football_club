package services.matches.tables.MatchReportTable

import cats.effect.IO
import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.MatchReport

private[matches] object MatchReportTable:
  private val insertSql = """
    INSERT INTO football_match_reports(world_id, match_id, revision, build, rules_version, native_report, report)
    VALUES (?, ?, ?, ?, ?, ?, ?)
    """
  private val readSql = "SELECT report, revision, build, rules_version FROM football_match_reports WHERE world_id = ? AND match_id = ? AND revision <= ?"

  def insert(connection: Connection, world: CareerId, fixture: MatchId, native: Json, report: MatchReport): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(insertSql)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      statement.setLong(3, report.revision)
      statement.setString(4, report.build)
      statement.setInt(5, report.rulesVersion)
      statement.setString(6, native.noSpaces)
      statement.setString(7, report.asJson.noSpaces)
      require(statement.executeUpdate() == 1)
    }
  }

  def read(connection: Connection, world: CareerId, fixture: MatchId, revision: Long = Long.MaxValue): IO[Either[CareerError, Option[MatchReport]]] = IO.blocking {
    Using.resource(connection.prepareStatement(readSql)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      statement.setLong(3, revision)
      Using.resource(statement.executeQuery()) { rows =>
        if !rows.next() then Right(None)
        else decode[MatchReport](rows.getString(1)) match
          case Right(report) if report.schemaVersion == 1 && report.rulesVersion == 1 &&
              report.coverage == MatchReport.coverageV1 && report.revision == rows.getLong(2) &&
              report.build.nonEmpty && report.build == rows.getString(3) && report.rulesVersion == rows.getInt(4) =>
            Right(Some(report))
          case _ => Left(CareerError.InvalidState("比赛报告版本不受支持或元数据不一致。"))
      }
    }
  }
