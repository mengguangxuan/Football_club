package services.matches

import cats.effect.{IO, IOApp, Resource}
import io.circe.Json
import java.sql.DriverManager
import services.career.objects.CareerId
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.{MatchReport, TeamAnalysis}
import services.matches.tables.MatchReportTable.{MatchReportTable, MatchReportTableInitializer}
import services.squad.objects.TeamId

object ManagerReportTableTest extends IOApp.Simple:
  def run: IO[Unit] =
    val fixture = MatchId("same-fixture")
    val first = CareerId("first")
    val second = CareerId("second")
    val native = Json.obj("rulesVersion" -> Json.fromInt(1))
    val one = MatchReport(Vector.empty, Vector.empty)
    val two = one.copy(teams = Vector(TeamAnalysis(TeamId("home"), Some(0), None, None, None, None, None, None)))
    Resource.fromAutoCloseable(IO.blocking {
      Class.forName("org.sqlite.JDBC")
      DriverManager.getConnection("jdbc:sqlite::memory:")
    }).use { db =>
      def insert(id: CareerId, report: MatchReport) = MatchReportTable.insert(db, id, fixture, 7, "test", native, report)
      for
        _ <- MatchReportTableInitializer.initialize(db)
        _ <- insert(first, one)
        absent <- MatchReportTable.read(db, second, fixture)
        _ <- IO(assert(absent.isEmpty))
        _ <- insert(second, two)
        duplicate <- insert(first, two).attempt
        a <- MatchReportTable.read(db, first, fixture)
        b <- MatchReportTable.read(db, second, fixture)
        _ <- IO(assert(duplicate.isLeft && a.contains(one) && b.contains(two)))
      yield ()
    }
