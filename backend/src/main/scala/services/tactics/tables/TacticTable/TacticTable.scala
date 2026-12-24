package services.tactics.tables.TacticTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.tactics.objects.{Tactic, TacticId}
import services.squad.objects.{CoachId, TeamId}
import services.timeline.objects.{ReadAt, WriteStep}

private[tactics] object TacticTable:
  private val insertSql = """INSERT INTO tactic_versions
    (world_id,tactic_id,version,team_id,revision,coach_id,payload) VALUES (?,?,?,?,?,?,?)"""
  def append(c: Connection, step: WriteStep, team: TeamId, coach: Option[CoachId], tactic: Tactic): IO[Unit] =
    IO.blocking {
      Using.resource(c.prepareStatement(insertSql)) { q =>
        q.setString(1, step.at.worldId.value)
        q.setString(2, tactic.id.value)
        q.setInt(3, tactic.version)
        q.setString(4, team.value)
        q.setLong(5, step.at.revision)
        q.setString(6, coach.map(_.value).orNull)
        q.setString(7, tactic.asJson.noSpaces)
        q.executeUpdate()
        ()
      }
    }

  private val readSql = """SELECT team_id,payload FROM tactic_versions
    WHERE world_id=? AND tactic_id=? AND revision<=? AND (? IS NULL OR version=?)
    ORDER BY version DESC LIMIT 1"""
  def read(c: Connection, at: ReadAt, id: TacticId, version: Option[Int]): IO[Option[(TeamId, Tactic)]] =
    IO.blocking {
      Using.resource(c.prepareStatement(readSql)) { q =>
        q.setString(1, at.worldId.value)
        q.setString(2, id.value)
        q.setLong(3, at.revision)
        q.setObject(4, version.map(Int.box).orNull)
        q.setObject(5, version.map(Int.box).orNull)
        Using.resource(q.executeQuery()) { rows =>
          Option.when(rows.next())(TeamId(rows.getString(1)) -> decode[Tactic](rows.getString(2)).fold(throw _, identity))
        }
      }
    }

  private val latestSql = """SELECT payload FROM (
    SELECT payload, tactic_id, ROW_NUMBER() OVER (PARTITION BY tactic_id ORDER BY version DESC) AS rank
    FROM tactic_versions WHERE world_id=? AND team_id=? AND revision<=?
    ) WHERE rank=1 ORDER BY tactic_id"""
  def latest(c: Connection, at: ReadAt, team: TeamId): IO[Vector[Tactic]] = IO.blocking {
    Using.resource(c.prepareStatement(latestSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setString(2, team.value)
      q.setLong(3, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        val result = Vector.newBuilder[Tactic]
        while rows.next() do result += decode[Tactic](rows.getString(1)).fold(throw _, identity)
        result.result()
      }
    }
  }
