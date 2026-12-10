package services.matches.tables.MatchEngineStateTable

import services.career.objects.CareerId
import services.matches.objects.MatchId
import cats.effect.IO
import java.sql.Connection
import java.util.Base64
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
        Option.when(rows.next())(Base64.getEncoder.encodeToString(rows.getBytes(1)))
      }
    }
  }

  private val saveSql = """
    INSERT INTO football_match_engine_state(world_id, match_id, snapshot) VALUES (?, ?, ?)
    ON CONFLICT(world_id, match_id) DO UPDATE SET snapshot = excluded.snapshot
    """
  private val deleteSql = "DELETE FROM football_match_engine_state WHERE world_id = ? AND match_id = ?"

  def save(connection: Connection, world: CareerId, fixture: MatchId, snapshot: Option[String]): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(snapshot.fold(deleteSql)(_ => saveSql))) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      snapshot.foreach(value => statement.setBytes(3, Base64.getDecoder.decode(value)))
      statement.executeUpdate()
      ()
    }
  }
