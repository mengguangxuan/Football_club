package services.career.tables.CareerTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import services.career.objects.{Career, CareerId}

private[career] object CareerTable:
  private val insertSql = """
    INSERT INTO football_careers(world_id,owner_id,seed,opening_id,format_version)
    VALUES (?,?,?,?,?) ON CONFLICT DO NOTHING
    """
  def insert(c: Connection, career: Career): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      q.setString(1, career.id.value)
      q.setString(2, career.ownerId)
      q.setLong(3, career.seed)
      q.setString(4, career.openingId.orNull)
      q.setInt(5, career.formatVersion)
      q.executeUpdate() == 1
    }
  }

  private val readSql = "SELECT owner_id,seed,opening_id,format_version FROM football_careers WHERE world_id=?"
  def get(c: Connection, world: CareerId): IO[Option[Career]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, world.value)
      Using.resource(q.executeQuery()) { rows =>
        Option.when(rows.next())(Career(world, rows.getString(1), rows.getLong(2), Option(rows.getString(3)), rows.getInt(4)))
      }
    }
  }

  private val forOpeningSql = "SELECT world_id,owner_id FROM football_careers WHERE opening_id=?"
  def forOpening(c: Connection, opening: String): IO[Vector[(CareerId, String)]] = IO.blocking {
    Using.resource(c.prepareStatement(forOpeningSql)) { q =>
      q.setString(1, opening)
      Using.resource(q.executeQuery()) { rows =>
        val result = Vector.newBuilder[(CareerId, String)]
        while rows.next() do result += CareerId(rows.getString(1)) -> rows.getString(2)
        result.result()
      }
    }
  }
