package services.matches

import cats.effect.{IO, IOApp, Resource}
import io.circe.{Json, JsonObject}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import scala.util.Using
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
    val one = MatchReport(fixture, 9, 11, "test", 7, MatchResult(0, 0), MatchResult(0, 0),
      Vector(TeamId("home"), TeamId("away")), Vector(Vector(AthleteId("a")), Vector(AthleteId("b"))),
      JsonObject("extension" -> Json.arr(Json.fromInt(7), Json.Null)))
    val two = one.copy(build = "other")
    Resource.fromAutoCloseable(IO.blocking {
      Class.forName("org.sqlite.JDBC")
      DriverManager.getConnection("jdbc:sqlite::memory:")
    }).use { db =>
      def insert(id: CareerId, report: MatchReport) = MatchReportTable.insert(db, id, fixture, report)
      def legacyColumn = IO.blocking {
        Using.resource(db.createStatement())(_.executeUpdate(
          "ALTER TABLE football_match_reports ADD COLUMN native_report TEXT NOT NULL DEFAULT '{}'"))
      }
      for
        _ <- MatchReportTableInitializer.initialize(db)
        _ <- legacyColumn
        _ <- MatchReportTableInitializer.initialize(db)
        _ <- MatchReportTableInitializer.initialize(db)
        _ <- IO.blocking {
          Using.resource(db.createStatement()) { q =>
            Using.resource(q.executeQuery("SELECT 1 FROM pragma_table_info('football_match_reports') WHERE name='native_report'")) { rows =>
              assert(!rows.next())
            }
          }
        }
        wrong <- insert(first, one.copy(matchId = MatchId("other"))).attempt
        _ <- IO(assert(wrong.isLeft))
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
        _ <- insert(CareerId("previous-schema"), one.copy(schemaVersion = 8))
        unsupported <- MatchReportTable.read(db, CareerId("previous-schema"), fixture)
        _ <- insert(CareerId("old"), one.copy(rulesVersion = 10))
        old <- MatchReportTable.read(db, CareerId("old"), fixture)
        _ <- insert(CareerId("incomplete"), one.copy(statistics = JsonObject.empty))
        incomplete <- MatchReportTable.read(db, CareerId("incomplete"), fixture)
        _ <- IO(assert(unsupported.isLeft && old.isLeft && incomplete.isLeft))
        _ <- legacyColumn
        refused <- MatchReportTableInitializer.initialize(db).attempt
        _ <- IO.blocking {
          assert(refused.left.exists(_.getMessage.contains("FOOTBALL_DB_PATH")))
          Using.resource(db.createStatement()) { q =>
            Using.resource(q.executeQuery("SELECT COUNT(native_report) FROM football_match_reports")) { rows =>
              assert(rows.next() && rows.getInt(1) == 5)
            }
          }
        }
      yield ()
    }
