package services.matches.tables.MatchVersionTable

import cats.effect.IO
import java.sql.{Connection, PreparedStatement, ResultSet}
import scala.util.Using
import io.circe.parser.decode
import io.circe.syntax.*
import java.time.Instant
import services.competition.objects.SeasonId
import services.matches.objects.*
import services.matches.objects.apiTypes.{MatchAppearances, Player, PlayingTime, SeasonResult}
import services.squad.objects.{CoachAppointment, TeamId}
import services.timeline.objects.ReadAt
import services.career.objects.{CareerError, CareerId}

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

  private val hasFixturesSql = "SELECT 1 FROM match_versions WHERE world_id=? LIMIT 1"
  def hasFixtures(c: Connection, world: CareerId): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(hasFixturesSql)) { stmt =>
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

  // Read the registration, clock and native receipts without loading frozen athletes or event history.
  private val rosterSql = """
    SELECT m.match_id, m.home, m.away, m.state, m.kickoff_sec, m.kickoff_nano,
      json_extract(payload,'$.state.'||m.state||'.detail.openingPlans') AS opening,
      json_extract(payload,'$.state.'||m.state||'.detail.playerStates') AS observations,
      json_extract(payload,'$.state.'||m.state||'.detail.clock.matchTimeMs') AS ms,
      json_extract(payload,'$.state.'||m.state||'.detail.phase') AS phase,
      json_extract(payload,'$.state.Finished.result') AS result,
      json_extract(payload,'$.state.Finished.detail.score') AS score
    """

  private def opening(row: ResultSet): Vector[MatchPlan] =
    if row.getString("phase") == null then Vector.empty
    else if row.getString("observations") == null || row.getString("opening") == null then
      throw io.circe.DecodingFailure(DetailedMatch.incompatible, Nil)
    else decode[Vector[MatchPlan]](row.getString("opening")).fold(throw _, identity)

  private def readPlayers(row: ResultSet, plans: Vector[MatchPlan], team: Option[TeamId]): Vector[Player] =
    val id = MatchId(row.getString("match_id"))
    val now = row.getInt("ms")
    val phase = ManagerPhase.values.find(_.wire == row.getString("phase")).get
    val before = phase == ManagerPhase.PreMatch
    val finished = row.getString("state") == "Finished"
    require(finished == (phase == ManagerPhase.FullTime))
    if finished then
      def score(field: String) = decode[MatchResult](row.getString(field)).fold(throw _, identity)
      require(score("result") == score("score"))
    val states = decode[Vector[PlayerState]](row.getString("observations")).fold(throw _, identity)
    val byId = states.map(p => p.athleteId -> p).toMap
    require(PlayerState.consistent(plans, states, phase, now), "Invalid match roster")
    plans.filter(p => team.forall(_ == p.teamId)).flatMap { plan =>
      val lineup = plan.lineup
      val slots = lineup.starters.map(s => s.athleteId -> s.slotId).toMap
      lineup.athleteIds.map { athlete =>
        val state = Option.unless(before)(byId(athlete))
        val duration = state.flatMap(_.durationAt(now))
        val started = slots.contains(athlete) && duration.isDefined
        val status = state.map(_.status).getOrElse(
          slots.get(athlete).map(LineupStatus.OnField.apply).getOrElse(LineupStatus.Substitute))
        Player(id, plan.teamId, athlete, started, duration.getOrElse(0), status,
          state.flatMap(_.enteredMs), state.flatMap(_.leftMs), state.map(_.fitness), state.map(_.cards))
      }
    }

  private val teamPlayersSql = rosterSql + visibleSql + " AND match_id=?"
  def teamPlayers(c: Connection, at: ReadAt, id: MatchId, team: TeamId): IO[Either[CareerError, Vector[Player]]] =
    IO.blocking {
      Using.resource(c.prepareStatement(teamPlayersSql)) { stmt =>
        stmt.setString(1, at.worldId.value)
        stmt.setLong(2, at.revision)
        stmt.setString(3, id.value)
        Using.resource(stmt.executeQuery()) { row =>
          if !row.next() then Left(CareerError.Missing("Match not found"))
          else if team.value != row.getString("home") && team.value != row.getString("away") then
            Left(CareerError.InvalidInput("Team is not playing"))
          else
            val plans = opening(row)
            Either.cond(plans.exists(_.teamId == team), readPlayers(row, plans, Some(team)),
              CareerError.InvalidState("No detailed lineup"))
        }
      }
    }

  private val recentSql = rosterSql + visibleSql + """
    AND state='Finished' AND (home=? OR away=?) ORDER BY kickoff_sec DESC, kickoff_nano DESC, match_id LIMIT ?
    """

  def recentPlayers(c: Connection, at: ReadAt, team: TeamId,
      coach: Option[CoachAppointment]): IO[Vector[MatchAppearances]] = IO.blocking {
    Using.resource(c.prepareStatement(recentSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setLong(2, at.revision)
      stmt.setString(3, team.value)
      stmt.setString(4, team.value)
      stmt.setInt(5, if coach.isEmpty then 1 else -1)
      Using.resource(stmt.executeQuery()) { rows =>
        Iterator.continually(rows.next()).takeWhile(identity).map { _ =>
          val plans = opening(rows)
          Option.when(plans.exists(p => p.teamId == team && coach.forall(p.coach.contains))) {
            MatchAppearances(MatchId(rows.getString("match_id")), readPlayers(rows, plans, Some(team)).map(_.playingTime),
              Instant.ofEpochSecond(rows.getLong("kickoff_sec"), rows.getInt("kickoff_nano")))
          }
        }.takeWhile(_.isDefined).flatten.toVector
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

  private val teamRange = """
    AND (home=? OR away=?) AND (kickoff_sec,kickoff_nano)>=(?,?) AND (kickoff_sec,kickoff_nano)<(?,?)
    ORDER BY kickoff_sec,kickoff_nano,match_id
    """
  private def bindRange(stmt: PreparedStatement, world: CareerId, revision: Long, team: TeamId,
      from: Instant, until: Instant): Unit =
    stmt.setString(1, world.value)
    stmt.setLong(2, revision)
    stmt.setString(3, team.value)
    stmt.setString(4, team.value)
    stmt.setLong(5, from.getEpochSecond)
    stmt.setInt(6, from.getNano)
    stmt.setLong(7, until.getEpochSecond)
    stmt.setInt(8, until.getNano)

  private val historySql = rosterSql + visibleSql + " AND state='Finished'" + teamRange
  def registrations(c: Connection, at: ReadAt, team: TeamId, from: Instant, until: Instant):
      IO[Vector[(MatchId, Instant, TeamId, Option[Vector[Player]])]] = IO.blocking {
    Using.resource(c.prepareStatement(historySql)) { stmt =>
      bindRange(stmt, at.worldId, at.revision, team, from, until)
      Using.resource(stmt.executeQuery()) { rows =>
        Iterator.continually(rows.next()).takeWhile(identity).map { _ =>
          val plans = opening(rows)
          val kickoff = Instant.ofEpochSecond(rows.getLong("kickoff_sec"), rows.getInt("kickoff_nano"))
          val opponent = if team.value == rows.getString("home") then "away" else "home"
          val players = Option.when(plans.exists(_.teamId == team))(readPlayers(rows, plans, Some(team)))
          (MatchId(rows.getString("match_id")), kickoff, TeamId(rows.getString(opponent)), players)
        }.toVector
      }
    }
  }

  private val teamSql = "SELECT payload " + visibleSql + teamRange
  def teamFixtures(c: Connection, world: CareerId, revision: Long, team: TeamId, from: Instant, until: Instant): IO[Vector[Match]] =
    IO.blocking {
      Using.resource(c.prepareStatement(teamSql)) { stmt =>
        bindRange(stmt, world, revision, team, from, until)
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

  private val settledSql = rosterSql + """
    FROM match_versions m WHERE world_id=? AND match_id=? AND revision=? AND state='Finished'
    """
  def settledAt(c: Connection, at: ReadAt, id: MatchId): IO[Vector[PlayingTime]] = IO.blocking {
    Using.resource(c.prepareStatement(settledSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setString(2, id.value)
      stmt.setLong(3, at.revision)
      Using.resource(stmt.executeQuery()) { row =>
        if !row.next() then Vector.empty
        else
          val plans = opening(row)
          if plans.isEmpty then Vector.empty
          else readPlayers(row, plans, None).filter(_.enteredMs.isDefined).map(_.playingTime)
      }
    }
  }

  private val beforeSql = "SELECT payload " + visibleSql + """
    AND state='Scheduled' AND (kickoff_sec,kickoff_nano)<(?,?) ORDER BY kickoff_sec,kickoff_nano,match_id
    """
  def scheduledBefore(c: Connection, at: ReadAt, until: Instant): IO[Vector[Match]] = IO.blocking {
    Using.resource(c.prepareStatement(beforeSql)) { stmt =>
      stmt.setString(1, at.worldId.value)
      stmt.setLong(2, at.revision)
      stmt.setLong(3, until.getEpochSecond)
      stmt.setInt(4, until.getNano)
      Using.resource(stmt.executeQuery())(readMatches)
    }
  }
