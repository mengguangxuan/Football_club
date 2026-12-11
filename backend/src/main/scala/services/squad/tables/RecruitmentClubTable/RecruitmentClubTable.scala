package services.squad.tables.RecruitmentClubTable

import cats.effect.IO
import java.sql.Connection
import java.time.LocalDate
import scala.util.Using
import services.accounts.objects.ClubLeague
import services.squad.objects.apiTypes.SquadImport.ClubRoster

object RecruitmentClubTable:
  private val latestDateSql = """
    SELECT MAX(observed_on) FROM recruitment_clubs WHERE season_start = ? AND league = ?
    """

  def latestDate(connection: Connection, season: Int, league: ClubLeague): IO[Option[LocalDate]] = IO.blocking {
    Using.resource(connection.prepareStatement(latestDateSql)) { statement =>
      statement.setInt(1, season)
      statement.setString(2, ClubLeague.toString(league))
      Using.resource(statement.executeQuery()) { rows =>
        if rows.next() then Option(rows.getString(1)).map(LocalDate.parse(_)) else None
      }
    }
  }

  private val clearSql = "DELETE FROM recruitment_clubs WHERE season_start = ? AND league = ?"

  def clear(connection: Connection, season: Int, league: ClubLeague): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(clearSql)) { statement =>
      statement.setInt(1, season)
      statement.setString(2, ClubLeague.toString(league))
      statement.executeUpdate()
      ()
    }
  }

  private val insertSql = """
    INSERT INTO recruitment_clubs (season_start, league, team_id, name, observed_on) VALUES (?, ?, ?, ?, ?)
    """

  def insert(connection: Connection, season: Int, observedOn: LocalDate, squads: Vector[ClubRoster]): IO[Unit] =
    IO.blocking {
      Using.resource(connection.prepareStatement(insertSql)) { statement =>
        squads.foreach { squad =>
          statement.setInt(1, season)
          statement.setString(2, ClubLeague.toString(squad.league))
          statement.setInt(3, squad.teamId)
          statement.setString(4, squad.name)
          statement.setString(5, observedOn.toString)
          statement.addBatch()
        }
        statement.executeBatch()
        ()
      }
    }
