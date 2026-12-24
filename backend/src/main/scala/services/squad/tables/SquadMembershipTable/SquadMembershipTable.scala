package services.squad.tables.SquadMembershipTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.athlete.objects.AthleteId
import services.squad.objects.{SquadMembership, TeamId}
import services.timeline.objects.{ReadAt, WriteStep}

private[squad] object SquadMembershipTable:
  private val insertSql = """
    INSERT INTO squad_memberships(world_id,period_id,revision,team_id,athlete_id,cancelled,payload)
    VALUES (?,?,?,?,?,?,?)
    """
  def append(c: Connection, step: WriteStep, entries: Vector[(String, SquadMembership, Boolean)]): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      entries.foreach { (period, item, cancelled) =>
        q.setString(1, step.at.worldId.value)
        q.setString(2, period)
        q.setLong(3, step.at.revision)
        q.setString(4, item.teamId.value)
        q.setString(5, item.athleteId.value)
        q.setBoolean(6, cancelled)
        q.setString(7, item.asJson.noSpaces)
        q.addBatch()
      }
      q.executeBatch()
      ()
    }
  }

  // A period keeps the same parties. Apply cancellation only after selecting its last version.
  private def readSql(filter: String) = s"""
    SELECT p.period_id,p.payload FROM squad_memberships p
    WHERE p.world_id=? AND $filter p.revision=(
      SELECT MAX(r.revision) FROM squad_memberships r
      WHERE r.world_id=p.world_id AND r.period_id=p.period_id AND r.revision<=?
    ) AND p.cancelled=0 ORDER BY p.period_id
    """
  def periods(c: Connection, at: ReadAt, subject: Either[TeamId, AthleteId]): IO[Vector[(String, SquadMembership)]] =
    read(c, at, Some(subject))

  def all(c: Connection, at: ReadAt) = read(c, at, None).map(_.map(_._2))

  private def read(c: Connection, at: ReadAt, subject: Option[Either[TeamId, AthleteId]]) = IO.blocking {
    val filter = subject.fold("")(_.fold(_ => "p.team_id=? AND", _ => "p.athlete_id=? AND"))
    Using.resource(c.prepareStatement(readSql(filter))) { q =>
      q.setString(1, at.worldId.value)
      subject.foreach(item => q.setString(2, item.fold(_.value, _.value)))
      q.setLong(if subject.isDefined then 3 else 2, at.revision)
      Using.resource(q.executeQuery()) { rows =>
        val entries = Vector.newBuilder[(String, SquadMembership)]
        while rows.next() do entries += rows.getString(1) -> decode[SquadMembership](rows.getString(2)).fold(throw _, identity)
        entries.result()
      }
    }
  }
