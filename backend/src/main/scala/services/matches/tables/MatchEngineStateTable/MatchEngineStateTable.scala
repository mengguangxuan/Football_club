package services.matches.tables.MatchEngineStateTable

import services.career.objects.CareerId
import services.matches.objects.MatchId
import cats.effect.IO
import java.sql.Connection
import java.nio.charset.StandardCharsets.UTF_8
import scala.util.Using

private[matches] object MatchEngineStateTable:
  private val readSql = """
    SELECT snapshot FROM football_match_engine_state WHERE world_id = ? AND match_id = ?
    """

  def read(connection: Connection, world: CareerId, fixture: MatchId): IO[Option[String]] = IO.blocking {
    Using.resource(connection.prepareStatement(readSql)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      Using.resource(statement.executeQuery()) { rows =>
        Option.when(rows.next())(new String(rows.getBytes(1), UTF_8))
      }
    }
  }

  def save(connection: Connection, world: CareerId, fixture: MatchId, snapshot: Option[String]): IO[Unit] =
    snapshot match
      case Some(value) => upsert(connection, world, fixture, value)
      case None => delete(connection, world, fixture)

  private val upsertSql = """
    INSERT INTO football_match_engine_state(world_id, match_id, snapshot) VALUES (?, ?, ?)
    ON CONFLICT(world_id, match_id) DO UPDATE SET snapshot = excluded.snapshot
    """
  private def upsert(connection: Connection, world: CareerId, fixture: MatchId, snapshot: String): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(upsertSql)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      statement.setBytes(3, snapshot.getBytes(UTF_8))
      statement.executeUpdate()
      ()
    }
  }

  private val deleteSql = "DELETE FROM football_match_engine_state WHERE world_id = ? AND match_id = ?"
  private def delete(connection: Connection, world: CareerId, fixture: MatchId): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(deleteSql)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      statement.executeUpdate()
      ()
    }
  }
