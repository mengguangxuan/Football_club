package services.matches.tables.MatchVersionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import io.circe.parser.decode
import io.circe.syntax.*
import java.time.Instant
import services.competition.objects.SeasonId
import services.matches.objects.{Match, MatchId, MatchResult, Player}
import services.matches.objects.apiTypes.SeasonResult
import services.squad.objects.{CoachAppointment, TeamId}
import services.timeline.objects.ReadAt
import services.career.objects.CareerId

private[matches] object MatchVersionTable:
  private val appendSql = """
    INSERT INTO match_versions(world_id,match_id,revision,season_id,home,away,kickoff_sec,kickoff_nano,state,payload)
    VALUES(?,?,?,?,?,?,?,?,?,?)
    """
  def append(c: Connection, world: CareerId, revision: Long, fixtures: Vector[Match]): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(appendSql)) { stmt =>
      fixtures.foreach { m =>
        stmt.setString(1, world.value)
        stmt.setString(2, m.id.value)
        stmt.setLong(3, revision)
        stmt.setString(4, m.seasonId.value)
        stmt.setString(5, m.home.value)
        stmt.setString(6, m.away.value)
        stmt.setLong(7, m.kickoff.getEpochSecond)
        stmt.setInt(8, m.kickoff.getNano)
        stmt.setString(9, m.state.productPrefix)
        stmt.setString(10, m.asJson.noSpaces)
        stmt.addBatch()
      }
      stmt.executeBatch()
      ()
    }
  }

  def hasFixtures(c: Connection, world: CareerId): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement("SELECT 1 FROM match_versions WHERE world_id=? LIMIT 1")) { stmt =>
      stmt.setString(1, world.value)
      Using.resource(stmt.executeQuery())(_.next())
    }
  }

  private val visibleSql = """
    FROM match_versions m
    WHERE m.world_id=? AND m.revision=(
      SELECT MAX(v.revision) FROM match_versions v
      WHERE v.world_id=m.world_id AND v.match_id=m.match_id AND v.revision<=?
    )
    """
  private val getSql = "SELECT payload " + visibleSql + " AND match_id=?"
  def getAt(c: Connection, world: CareerId, revision: Long, id: MatchId): IO[Option[Match]] = IO.blocking {
    Using.resource(c.prepareStatement(getSql)) { stmt =>
      stmt.setString(1, world.value)
      stmt.setLong(2, revision)
      stmt.setString(3, id.value)
      Using.resource(stmt.executeQuery())(rows => readMatches(rows).headOption)
    }
  }

  private val conflictSql = "SELECT payload " + visibleSql + """
    AND (match_id=? OR ((kickoff_sec,kickoff_nano)=(?,?) AND (home IN (?,?) OR away IN (?,?)))) LIMIT 1
    """

  def conflict(c: Connection, at: ReadAt, fixture: Match): IO[Vector[Match]] = IO.blocking {
    Using.resource(c.prepareStatement(conflictSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setLong(2, at.revision)
      stmt.setString(3, fixture.id.value)
      stmt.setLong(4, fixture.kickoff.getEpochSecond)
      stmt.setInt(5, fixture.kickoff.getNano)
      stmt.setString(6, fixture.home.value)
      stmt.setString(7, fixture.away.value)
      stmt.setString(8, fixture.home.value)
      stmt.setString(9, fixture.away.value)
      Using.resource(stmt.executeQuery())(readMatches)
    }
  }

  private val recentSql = """
    SELECT m.match_id, json_extract(m.payload,'$.state.Finished.detail.players'),
      (SELECT json_extract(plan.value,'$.coach')
       FROM json_each(m.payload,'$.state.Finished.detail.openingPlans') plan
       WHERE json_extract(plan.value,'$.teamId')=? LIMIT 1),
      json_type(m.payload,'$.state.Finished.detail.openingPlans')
    """ + visibleSql + """
    AND state='Finished' AND (home=? OR away=?) ORDER BY kickoff_sec DESC, kickoff_nano DESC, match_id LIMIT ?
    """

  def recentPlayers(c: Connection, at: ReadAt, team: TeamId,
      coach: Option[CoachAppointment]): IO[Vector[(MatchId, Vector[Player])]] = IO.blocking {
    Using.resource(c.prepareStatement(recentSql)) { stmt =>
      stmt.setString(1, team.value)
      stmt.setString(2, at.worldId.value)
      stmt.setLong(3, at.revision)
      stmt.setString(4, team.value)
      stmt.setString(5, team.value)
      stmt.setInt(6, if coach.isEmpty then 1 else -1)
      Using.resource(stmt.executeQuery()) { rows =>
        val recent = Vector.newBuilder[(MatchId, Vector[Player])]
        def sameAppointment: Boolean =
          if rows.getString(4) != "array" then
            throw io.circe.DecodingFailure(services.matches.objects.DetailedMatch.incompatible, Nil)
          coach.forall { active =>
            Option(rows.getString(3)).exists(raw => decode[CoachAppointment](raw).fold(throw _, identity) == active)
          }
        while rows.next() && rows.getString(2) != null && sameAppointment do
          val players = decode[Vector[Player]](rows.getString(2)).fold(throw _, identity)
          recent += MatchId(rows.getString(1)) -> players.filter(_.teamId == team)
        recent.result()
      }
    }
  }

  private val playingSql = "SELECT 1 " + visibleSql + " AND m.state='Playing' LIMIT 1"
  def hasPlaying(c: Connection, at: ReadAt): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(playingSql)) { statement =>
      statement.setString(1, at.worldId.value)
      statement.setLong(2, at.revision)
      Using.resource(statement.executeQuery())(_.next())
    }
  }

  private val nextSql = "SELECT kickoff_sec,kickoff_nano " + visibleSql + """
    AND state='Scheduled' AND (kickoff_sec,kickoff_nano)<=(?,?) ORDER BY kickoff_sec,kickoff_nano LIMIT 1
    """
  def nextKickoff(c: Connection, at: ReadAt, through: Instant): IO[Option[Instant]] = IO.blocking {
    Using.resource(c.prepareStatement(nextSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setLong(2, at.revision)
      stmt.setLong(3, through.getEpochSecond)
      stmt.setInt(4, through.getNano)
      Using.resource(stmt.executeQuery()) { rows =>
        Option.when(rows.next())(Instant.ofEpochSecond(rows.getLong(1), rows.getLong(2)))
      }
    }
  }

  private val teamSql = "SELECT payload " + visibleSql + """
    AND (home=? OR away=?) AND (kickoff_sec,kickoff_nano)>=(?,?) AND (kickoff_sec,kickoff_nano)<(?,?)
    ORDER BY kickoff_sec,kickoff_nano,match_id
    """
  def teamFixtures(c: Connection, world: CareerId, revision: Long, team: TeamId, from: Instant, until: Instant): IO[Vector[Match]] =
    IO.blocking {
      Using.resource(c.prepareStatement(teamSql)) { stmt =>
        stmt.setString(1, world.value)
        stmt.setLong(2, revision)
        stmt.setString(3, team.value)
        stmt.setString(4, team.value)
        stmt.setLong(5, from.getEpochSecond)
        stmt.setInt(6, from.getNano)
        stmt.setLong(7, until.getEpochSecond)
        stmt.setInt(8, until.getNano)
        Using.resource(stmt.executeQuery())(readMatches)
      }
    }

  private val finishedSql = """
    SELECT match_id,home,away,json_extract(payload,'$.state.Finished.result')
    """ + visibleSql + " AND season_id=? AND state='Finished' ORDER BY match_id"
  def finished(c: Connection, at: ReadAt, season: SeasonId): IO[Vector[SeasonResult]] = IO.blocking {
    Using.resource(c.prepareStatement(finishedSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setLong(2, at.revision)
      stmt.setString(3, season.value)
      Using.resource(stmt.executeQuery()) { rows =>
        val results = Vector.newBuilder[SeasonResult]
        while rows.next() do
          val score = decode[MatchResult](rows.getString(4)).fold(throw _, identity)
          results += SeasonResult(MatchId(rows.getString(1)), TeamId(rows.getString(2)), TeamId(rows.getString(3)), score)
        results.result()
      }
    }
  }

  private def readMatches(rows: java.sql.ResultSet): Vector[Match] =
    Iterator.continually(rows.next()).takeWhile(identity).map(_ =>
      decode[Match](rows.getString(1)).fold(throw _, identity)).toVector

  private val settledSql = """
    SELECT payload FROM match_versions WHERE world_id=? AND match_id=? AND revision=? AND state='Finished'
    """
  def settledAt(c: Connection, at: ReadAt, id: MatchId): IO[Option[Match]] = IO.blocking {
    Using.resource(c.prepareStatement(settledSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setString(2, id.value)
      stmt.setLong(3, at.revision)
      Using.resource(stmt.executeQuery())(rows => readMatches(rows).headOption)
    }
  }
