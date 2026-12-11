package services.squad.tables.RecruitmentRosterTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import services.accounts.objects.ClubLeague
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
