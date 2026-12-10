package services.squad.tables.RecruitmentClubTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object RecruitmentClubTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS recruitment_clubs (
      season_start INTEGER NOT NULL,
      league TEXT NOT NULL,
      team_id INTEGER NOT NULL CHECK(team_id > 0),
      name TEXT NOT NULL,
      observed_on TEXT NOT NULL,
      PRIMARY KEY (season_start, league, team_id)
    )
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement())(_.executeUpdate(initializeSql))
    ()
  }
