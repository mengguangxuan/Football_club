package services.system

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import scala.util.Using
import services.matches.objects.Match
import SmokeData.world

private[system] object ReplayStorageRegression:
  def rejectLegacy: IO[Unit] = SmokeDatabase.empty { db =>
    for
      _ <- db.initialize(c => IO.blocking {
        Using.resource(c.createStatement()) { q =>
          q.executeUpdate("CREATE TABLE football_world_frames(payload TEXT)")
          q.executeUpdate("INSERT INTO football_world_frames VALUES ('original')")
          ()
        }
      })
      failed <- db.initialize(VersionedStore.initialize).attempt
      _ <- IO(assert(failed.left.exists(_.getMessage.contains("FOOTBALL_DB_PATH"))))
      _ <- db.run(c => IO.blocking {
        Using.resource(c.createStatement()) { q =>
          Using.resource(q.executeQuery("SELECT payload FROM football_world_frames")) { rows =>
            assert(rows.next() && rows.getString(1) == "original")
          }
        }
      })
    yield ()
  }

  def verify(database: Database, finished: Match): IO[Unit] =
    database.run { connection =>
      IO.blocking {
          Using.resource(connection.createStatement()) { statement =>
            Using.resource(statement.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE name IN ('football_match_replay_chunks','football_world_frames')")) { rows =>
              assert(rows.next() && rows.getInt(1) == 0)
            }
          }
          Using.resource(connection.prepareStatement("""
            SELECT payload FROM match_versions WHERE world_id = ? AND match_id = ? ORDER BY revision DESC LIMIT 1
            """)) { statement =>
            statement.setString(1, world.value)
            statement.setString(2, finished.id.value)
            Using.resource(statement.executeQuery()) { rows =>
              assert(rows.next() && decode[Match](rows.getString(1)).contains(finished))
            }
          }
      }
    }
