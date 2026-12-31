package services.squad.tables.SquadMembershipTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.{Connection, ResultSet}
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

  def periods(c: Connection, at: ReadAt, subject: Either[TeamId, AthleteId]): IO[Vector[(String, SquadMembership)]] =
    subject match
      case Left(team) => byTeam(c, at, team)
      case Right(athlete) => byAthlete(c, at, athlete)

  // A period keeps the same parties. Apply cancellation only after selecting its last version.
  private val selectSql = """
    SELECT p.period_id,p.payload FROM squad_memberships p
    WHERE p.world_id=?
    """
  private val latestSql = """
    AND p.revision=(
      SELECT MAX(r.revision) FROM squad_memberships r
      WHERE r.world_id=p.world_id AND r.period_id=p.period_id AND r.revision<=?
    ) AND p.cancelled=0 ORDER BY p.period_id
    """

  private val byTeamSql = selectSql + " AND p.team_id=?" + latestSql
  private def byTeam(c: Connection, at: ReadAt, team: TeamId): IO[Vector[(String, SquadMembership)]] = IO.blocking {
    Using.resource(c.prepareStatement(byTeamSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setString(2, team.value)
      q.setLong(3, at.revision)
      Using.resource(q.executeQuery())(readPeriods)
    }
  }

  private val byAthleteSql = selectSql + " AND p.athlete_id=?" + latestSql
  private def byAthlete(c: Connection, at: ReadAt, athlete: AthleteId): IO[Vector[(String, SquadMembership)]] = IO.blocking {
    Using.resource(c.prepareStatement(byAthleteSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setString(2, athlete.value)
      q.setLong(3, at.revision)
      Using.resource(q.executeQuery())(readPeriods)
    }
  }

  private val byAthletesSql = selectSql + " AND p.athlete_id IN (SELECT value FROM json_each(?))" + latestSql
  def byAthletes(c: Connection, at: ReadAt, ids: Set[AthleteId]): IO[Vector[SquadMembership]] = IO.blocking {
    Using.resource(c.prepareStatement(byAthletesSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setString(2, ids.asJson.noSpaces)
      q.setLong(3, at.revision)
      Using.resource(q.executeQuery())(readPeriods).map(_._2)
    }
  }

  private val allSql = selectSql + latestSql
  def all(c: Connection, at: ReadAt): IO[Vector[SquadMembership]] = IO.blocking {
    Using.resource(c.prepareStatement(allSql)) { q =>
      q.setString(1, at.worldId.value)
      q.setLong(2, at.revision)
      Using.resource(q.executeQuery())(readPeriods).map(_._2)
    }
  }

  private def readPeriods(rows: ResultSet): Vector[(String, SquadMembership)] =
    val entries = Vector.newBuilder[(String, SquadMembership)]
    while rows.next() do entries += rows.getString(1) -> decode[SquadMembership](rows.getString(2)).fold(throw _, identity)
    entries.result()
