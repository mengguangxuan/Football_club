package services.matches

import cats.effect.{IO, IOApp, Resource}
import io.circe.Json
import java.sql.DriverManager
import services.career.objects.CareerId
import services.matches.objects.{MatchId, MatchResult}
import services.matches.objects.apiTypes.MatchReport
import services.matches.tables.MatchReportTable.{MatchReportTable, MatchReportTableInitializer}


object ManagerReportTableTest extends IOApp.Simple:
  def run: IO[Unit] =
    val fixture = MatchId("same-fixture")
    val first = CareerId("first")
    val second = CareerId("second")
    val native = Json.obj("rulesVersion" -> Json.fromInt(1))
    val one = MatchReport(1, 1, "test", 7, MatchResult(0, 0), MatchResult(0, 0),
      MatchReport.coverageV1, Vector.empty, Vector.empty)
    val two = one.copy(build = "other")
    Resource.fromAutoCloseable(IO.blocking {
      Class.forName("org.sqlite.JDBC")
      DriverManager.getConnection("jdbc:sqlite::memory:")
    }).use { db =>
      def insert(id: CareerId, report: MatchReport) = MatchReportTable.insert(db, id, fixture, native, report)
      for
        _ <- MatchReportTableInitializer.initialize(db)
        _ <- insert(first, one)
        absent <- MatchReportTable.read(db, second, fixture)
        _ <- IO(assert(absent == Right(None)))
        _ <- insert(second, two)
        duplicate <- insert(first, two).attempt
        a <- MatchReportTable.read(db, first, fixture)
        b <- MatchReportTable.read(db, second, fixture)
        _ <- IO(assert(duplicate.isLeft && a == Right(Some(one)) && b == Right(Some(two))))
        earlier <- MatchReportTable.read(db, first, fixture, 6)
        _ <- IO(assert(earlier == Right(None)))
        _ <- insert(CareerId("future"), one.copy(schemaVersion = 2))
        unsupported <- MatchReportTable.read(db, CareerId("future"), fixture)
        _ <- IO(assert(unsupported.isLeft))
      yield ()
    }
