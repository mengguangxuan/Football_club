package services.system

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import scala.util.Using
import services.career.objects.{CareerId, CareerSnapshot}
import services.career.objects.apiTypes.WorldUpdate
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.matches.objects.*
import SmokeData.world

private[system] object ReplayStorageRegression:
  def verify(database: Database, first: CareerSnapshot, finished: Match): IO[Unit] =
    val legacyWorld = CareerId("legacy-replay")
    val legacy = first.copy(revision = 0)
    val expected = finished.state match
      case MatchState.Finished(_, Some(detail)) => detail
      case _ => throw new AssertionError("Expected finished replay")
    database.run { connection =>
      for
        _ <- IO.blocking {
          Using.resource(connection.createStatement()) { statement =>
            Using.resource(statement.executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE name='football_match_replay_chunks'")) { rows =>
              assert(rows.next() && rows.getInt(1) == 0)
            }
          }
          Using.resource(connection.prepareStatement("""
            SELECT COUNT(*) FROM football_world_frames WHERE world_id = ? AND json_type(payload, '$.state.matches') IS NOT NULL
            """)) { statement =>
            statement.setString(1, world.value)
            Using.resource(statement.executeQuery()) { rows =>
              assert(rows.next())
              assert(rows.getInt(1) == 0)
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
          Using.resource(connection.prepareStatement("""
            INSERT INTO football_world_frames(world_id, revision, world_second, world_nano, payload)
            VALUES (?, 0, ?, ?, ?)
            """)) { statement =>
            statement.setString(1, legacyWorld.value)
            statement.setLong(2, legacy.state.at.getEpochSecond)
            statement.setInt(3, legacy.state.at.getNano)
            statement.setString(4, legacy.asJson.noSpaces)
            statement.executeUpdate()
          }
        }
        before <- WorldFrameTable.latest(connection, legacyWorld)
        _ <- WorldFrameTable.append(connection, legacyWorld, Vector(legacy.copy(revision = 1)),
          "first-new-write", "{}", WorldUpdate(legacyWorld, 1, Vector.empty))
        history <- WorldFrameTable.history(connection, legacyWorld, -1, 10)
        _ <- IO {
          assert(before.contains(legacy))
          assert(history == Vector(legacy, legacy.copy(revision = 1)))
        }
      yield ()
    }
