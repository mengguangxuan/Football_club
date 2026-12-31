package services.squad.tables.RecruitmentRosterTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import services.accounts.objects.ClubLeague
import services.athlete.objects.AthleteId
import services.squad.objects.{Team, TeamId}
import services.squad.objects.apiTypes.SquadImport.ClubRoster

object RecruitmentRosterTable:
  private val clearSql = "DELETE FROM recruitment_roster_players WHERE season_start = ? AND league = ?"

  def clear(connection: Connection, season: Int, league: ClubLeague): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(clearSql)) { statement =>
      statement.setInt(1, season)
      statement.setString(2, ClubLeague.toString(league))
      statement.executeUpdate()
      ()
    }
  }

  private val insertSql = """
    INSERT INTO recruitment_roster_players (season_start, league, team_id, athlete_id, name, age, position, shirt_number)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
    """

  def insert(connection: Connection, season: Int, squads: Vector[ClubRoster]): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(insertSql)) { statement =>
      for
        squad <- squads
        player <- squad.players
      do
        statement.setInt(1, season)
        statement.setString(2, ClubLeague.toString(squad.league))
        statement.setInt(3, squad.teamId)
        statement.setString(4, player.athleteId.value)
        statement.setString(5, player.name)
        statement.setObject(6, player.age.map(Int.box).orNull)
        statement.setString(7, player.position.orNull)
        statement.setObject(8, player.shirtNumber.map(Int.box).orNull)
        statement.addBatch()
      statement.executeBatch()
      ()
    }
  }

  // The snapshot lists André Almeida twice. The valuation snapshot places him at Racing.
  private val marketSql = """
    SELECT team_id,c.name,league,p.athlete_id FROM recruitment_clubs c
    JOIN recruitment_roster_players p USING(season_start,league,team_id)
    WHERE season_start=2026 AND observed_on='2026-12-11'
    AND NOT (team_id=532 AND p.athlete_id='api-football-41157')
    ORDER BY team_id,athlete_id
    """
  def market(c: Connection): IO[Vector[(Team, AthleteId)]] = IO.blocking {
    Using.resource(c.prepareStatement(marketSql)) { q =>
      Using.resource(q.executeQuery()) { rows =>
        val items = Vector.newBuilder[(Team, AthleteId)]
        while rows.next() do
          val team = Team(TeamId("market-" + rows.getInt(1)), rows.getString(2),
            marketLeague = Some(ClubLeague.valueOf(rows.getString(3))))
          items += team -> AthleteId(rows.getString(4))
        items.result()
      }
    }
  }
