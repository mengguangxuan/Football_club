package services.matches

import cats.effect.{IO, IOApp, Resource}
import java.sql.DriverManager
import services.career.objects.CareerId
import services.matches.objects.MatchId
import services.matches.tables.MatchEngineStateTable.{MatchEngineStateTable, MatchEngineStateTableInitializer}

object MatchEngineStateTableTest extends IOApp.Simple:
  def run: IO[Unit] =
    val world = CareerId("first")
    val other = CareerId("other")
    val fixture = MatchId("match")
    val next = MatchId("next")
    Resource.fromAutoCloseable(IO.blocking {
      Class.forName("org.sqlite.JDBC")
      DriverManager.getConnection("jdbc:sqlite::memory:")
    }).use { c =>
      def read = MatchEngineStateTable.read(c, world, fixture)
      def save(value: Option[String]) = MatchEngineStateTable.save(c, world, fixture, value)
      for
        _ <- MatchEngineStateTableInitializer.initialize(c)
        _ <- IO.blocking(c.setAutoCommit(false))
        _ <- save(Some("开场"))
        _ <- MatchEngineStateTable.save(c, other, fixture, Some("another career"))
        _ <- MatchEngineStateTable.save(c, world, next, Some("another fixture"))
        _ <- IO.blocking(c.commit())
        _ <- save(Some("半场"))
        updated <- read
        _ <- save(None)
        absent <- read
        _ <- IO.blocking(c.rollback())
        restored <- read
        _ <- IO(assert(updated.contains("半场") && absent.isEmpty && restored.contains("开场")))
        _ <- save(None)
        _ <- save(None)
        _ <- IO.blocking(c.commit())
        removed <- read
        sameId <- MatchEngineStateTable.read(c, other, fixture)
        sameWorld <- MatchEngineStateTable.read(c, world, next)
        _ <- IO(assert(removed.isEmpty && sameId.contains("another career") && sameWorld.contains("another fixture")))
      yield ()
    }
