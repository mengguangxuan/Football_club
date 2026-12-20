package services.timeline.tables.OperationTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.timeline.objects.Operation.Pending

private[timeline] object OperationTable:
  private val readSql = "SELECT request_key, receipt FROM timeline_operations WHERE world_id=? AND operation_id=?"
  def find(c: Connection, write: WorldWrite): IO[Option[(String, WorldUpdate)]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, write.worldId.value)
      q.setString(2, write.operationId)
      Using.resource(q.executeQuery()) { rows =>
        Option.when(rows.next())(rows.getString(1) -> decode[WorldUpdate](rows.getString(2)).fold(throw _, identity))
      }
    }
  }

  private val insertSql = """
    INSERT INTO timeline_operations(world_id,operation_id,request_key,first_revision,last_revision,receipt)
    VALUES (?,?,?,?,?,?)
    """
  def finish(c: Connection, operation: Pending, update: WorldUpdate): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      q.setString(1, operation.write.worldId.value)
      q.setString(2, operation.write.operationId)
      q.setString(3, operation.key)
      q.setLong(4, operation.base.revision + 1)
      q.setLong(5, update.revision)
      q.setString(6, update.asJson.noSpaces)
      require(q.executeUpdate() == 1)
    }
  }
