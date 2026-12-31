package services.athlete.tables.AthleteVersionTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import java.time.Instant
import scala.util.Using
import services.athlete.objects.{Athlete, AthleteAttributes, AthleteCondition, AthleteId, AthleteProfile}
import services.timeline.objects.{ReadAt, WriteStep}

private[athlete] object AthleteVersionTable:
  private val insertSql = """
    INSERT INTO athlete_versions(world_id,athlete_id,revision,profile,attributes,fitness,unavailable_until)
    VALUES (?,?,?,?,?,?,?)
    """
  def appendChanged(c: Connection, step: WriteStep, athletes: Vector[Athlete]): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      athletes.foreach { p =>
        q.setString(1, step.at.worldId.value)
        q.setString(2, p.id.value)
        q.setLong(3, step.at.revision)
        q.setString(4, p.profile.asJson.noSpaces)
        q.setString(5, p.attributes.asJson.noSpaces)
        q.setInt(6, p.condition.fitness)
        q.setString(7, p.condition.unavailableUntil.map(_.toString).orNull)
        q.addBatch()
      }
      q.executeBatch()
      ()
    }
  }

  private val conditionsSql = """
    SELECT athlete_id,revision,fitness,unavailable_until FROM athlete_versions
    WHERE world_id=? AND revision<=? AND athlete_id IN (SELECT value FROM json_each(?))
    ORDER BY athlete_id,revision
    """
  def conditions(c: Connection, at: ReadAt, ids: Set[AthleteId]): IO[Vector[(AthleteId, Long, AthleteCondition)]] =
    IO.blocking {
      Using.resource(c.prepareStatement(conditionsSql)) { q =>
        q.setString(1, at.worldId.value)
        q.setLong(2, at.revision)
        q.setString(3, ids.asJson.noSpaces)
        Using.resource(q.executeQuery()) { rows =>
          val result = Vector.newBuilder[(AthleteId, Long, AthleteCondition)]
          var previous = Option.empty[(AthleteId, AthleteCondition)]
          while rows.next() do
            val id = AthleteId(rows.getString(1))
            val value = AthleteCondition(rows.getInt(3), Option(rows.getString(4)).map(Instant.parse))
            if !previous.contains(id -> value) then result += ((id, rows.getLong(2), value))
            previous = Some(id -> value)
          result.result()
        }
      }
    }

  private val readSql = """
    WITH selected AS (
      SELECT world_id, athlete_id, MAX(revision) AS revision FROM athlete_versions
      WHERE world_id=? AND revision<=? AND athlete_id IN (SELECT value FROM json_each(?))
      GROUP BY world_id, athlete_id
    )
    SELECT athlete_id,profile,attributes,fitness,unavailable_until
    FROM athlete_versions JOIN selected USING(world_id, athlete_id, revision) ORDER BY athlete_id
    """
  def getManyAt(c: Connection, at: ReadAt, ids: Set[AthleteId]): IO[Vector[Athlete]] = IO.blocking {
    Using.resource(c.prepareStatement(readSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      q.setString(3, ids.asJson.noSpaces)
      Using.resource(q.executeQuery()) { rows =>
        val players = Vector.newBuilder[Athlete]
        while rows.next() do
          val profile = decode[AthleteProfile](rows.getString(2)).fold(throw _, identity)
          val attributes = decode[AthleteAttributes](rows.getString(3)).fold(throw _, identity)
          val condition = AthleteCondition(rows.getInt(4), Option(rows.getString(5)).map(Instant.parse))
          players += Athlete(AthleteId(rows.getString(1)), profile, attributes, condition)
        players.result()
      }
    }
  }
