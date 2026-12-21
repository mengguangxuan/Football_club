package services.training.tables.TrainingTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.training.objects.TrainingSession
import services.timeline.objects.{ReadAt, WriteStep}

private[training] object TrainingTable:
  private val insertSql = "INSERT INTO training_versions(world_id,training_id,revision,payload) VALUES(?,?,?,?)"
  def append(c: Connection, step: WriteStep, session: TrainingSession): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      q.setString(1, step.at.worldId.value)
      q.setString(2, session.id.value)
      q.setLong(3, step.at.revision)
      q.setString(4, session.asJson.noSpaces)
      q.executeUpdate()
      ()
    }
  }

  private val readSql = """
    SELECT payload FROM training_versions t WHERE world_id=? AND revision=(
      SELECT MAX(revision) FROM training_versions WHERE world_id=t.world_id AND training_id=t.training_id AND revision<=?)
      ORDER BY training_id
    """
  def read(c: Connection, at: ReadAt): IO[Vector[TrainingSession]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        val result = Vector.newBuilder[TrainingSession]
        while rows.next() do result += decode[TrainingSession](rows.getString(1)).fold(throw _, identity)
        result.result()
      }
    }
  }
