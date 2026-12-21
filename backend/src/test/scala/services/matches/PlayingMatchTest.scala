package services.matches

import cats.effect.{IO, IOApp, Resource}
import java.sql.DriverManager
import java.time.Instant
import scala.util.Using
import services.career.objects.CareerId
import services.matches.api.{HasPlayingMatchMessage, InitializeMatchVersionsMessage}
import services.timeline.objects.ReadAt

object PlayingMatchTest extends IOApp.Simple:
  def run: IO[Unit] =
    Resource.fromAutoCloseable(IO.blocking {
      Class.forName("org.sqlite.JDBC")
      DriverManager.getConnection("jdbc:sqlite::memory:")
    }).use { c =>
      def playing(r: Long) = HasPlayingMatchMessage(ReadAt(CareerId("a"), r, Instant.EPOCH)).plan(c)
      for
        _ <- InitializeMatchVersionsMessage.plan(c)
        _ <- IO.blocking {
          Using.resource(c.createStatement())(_.executeUpdate("""
            INSERT INTO match_versions(world_id,match_id,revision,state,season_id,home,away,kickoff_sec,kickoff_nano,payload)
            SELECT column1,column2,column3,column4,'season','home','away',0,0,'{}' FROM (VALUES
              ('a','m',1,'Scheduled'), ('a','m',2,'Playing'), ('a','m',3,'Finished'), ('b','m',1,'Playing'))
            """))
        }
        before <- playing(1)
        during <- playing(2)
        after <- playing(3)
        _ <- IO(assert(!before && during && !after))
      yield ()
    }
