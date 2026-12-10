package services.squad.tables.RecruitmentRosterTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object RecruitmentRosterTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS recruitment_roster_players (
      season_start INTEGER NOT NULL,
      league TEXT NOT NULL,
      team_id INTEGER NOT NULL,
      athlete_id TEXT NOT NULL,
      name TEXT NOT NULL,
      age INTEGER,
      position TEXT,
      shirt_number INTEGER,
      PRIMARY KEY (season_start, league, team_id, athlete_id),
      FOREIGN KEY (season_start, league, team_id) REFERENCES recruitment_clubs (season_start, league, team_id)
    )
    """

  private val athleteIndexSql = """
    CREATE INDEX IF NOT EXISTS recruitment_roster_athlete
    ON recruitment_roster_players (athlete_id, season_start)
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      statement.executeUpdate(initializeSql)
      statement.executeUpdate(athleteIndexSql)
      ()
    }
  }
