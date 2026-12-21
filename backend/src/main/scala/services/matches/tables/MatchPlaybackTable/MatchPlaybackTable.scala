package services.matches.tables.MatchPlaybackTable

import services.career.objects.CareerId
import services.matches.objects.{MatchFrame, MatchId}
import cats.effect.IO
import io.circe.parser.decode
import java.sql.Connection
import scala.util.Using

private[matches] object MatchPlaybackTable:
  private val readSql = """
    SELECT frames FROM football_match_playback
    WHERE world_id = ? AND match_id = ? AND end_minute > ? AND end_minute <= ?
    ORDER BY end_minute
    """

  def read(connection: Connection, world: CareerId, fixture: MatchId, after: Int, through: Int): IO[Vector[MatchFrame]] =
    IO.blocking {
      Using.resource(connection.prepareStatement(readSql)) { statement =>
        statement.setString(1, world.value)
        statement.setString(2, fixture.value)
        statement.setInt(3, after)
        statement.setInt(4, through)
        Using.resource(statement.executeQuery()) { rows =>
          val frames = Vector.newBuilder[MatchFrame]
          while rows.next() do frames ++= decode[Vector[MatchFrame]](rows.getString(1)).fold(throw _, identity)
          frames.result()
        }
      }
    }
