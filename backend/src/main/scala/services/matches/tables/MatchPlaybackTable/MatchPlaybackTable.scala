package services.matches.tables.MatchPlaybackTable

import services.career.objects.CareerId
import services.matches.objects.{MatchFrame, MatchId}
import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using

private[matches] object MatchPlaybackTable:
  private val insertSql = """
    INSERT INTO football_match_coordinates(world_id, match_id, revision, frames) VALUES (?, ?, ?, ?)
    """

  def append(connection: Connection, world: CareerId, fixture: MatchId, revision: Long,
      frames: Vector[MatchFrame]): IO[Unit] =
    if frames.isEmpty then IO.unit
    else IO.blocking {
      Using.resource(connection.prepareStatement(insertSql)) { statement =>
        statement.setString(1, world.value)
        statement.setString(2, fixture.value)
        statement.setLong(3, revision)
        statement.setString(4, frames.asJson.noSpaces)
        require(statement.executeUpdate() == 1)
      }
    }

  private val readSql = """
    SELECT frames FROM football_match_coordinates
    WHERE world_id = ? AND match_id = ? AND revision > ? AND revision <= ?
    ORDER BY revision
    """

  def read(connection: Connection, world: CareerId, fixture: MatchId, after: Long, through: Long): IO[Vector[MatchFrame]] =
    IO.blocking {
      Using.resource(connection.prepareStatement(readSql)) { statement =>
        statement.setString(1, world.value)
        statement.setString(2, fixture.value)
        statement.setLong(3, after)
        statement.setLong(4, through)
        Using.resource(statement.executeQuery()) { rows =>
          val frames = Vector.newBuilder[MatchFrame]
          while rows.next() do frames ++= decode[Vector[MatchFrame]](rows.getString(1)).fold(throw _, identity)
          frames.result()
        }
      }
    }
