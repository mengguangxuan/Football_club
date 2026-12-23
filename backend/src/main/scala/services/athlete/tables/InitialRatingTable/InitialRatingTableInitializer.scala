package services.athlete.tables.InitialRatingTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

private[athlete] object InitialRatingTableInitializer:
  private val createSql = """
    CREATE TABLE IF NOT EXISTS athlete_initial_ratings (
      opening_id TEXT NOT NULL, athlete_id TEXT NOT NULL, season_start INTEGER NOT NULL,
      name TEXT NOT NULL, position TEXT NOT NULL, age INTEGER,
      model TEXT NOT NULL, stats_season INTEGER NOT NULL,
      source TEXT NOT NULL CHECK(source IN ('MatchStats','BodyProfile','Roster')),
      minutes INTEGER NOT NULL CHECK(minutes >= 0), competition INTEGER,
      attributes TEXT NOT NULL CHECK(json_valid(attributes)),
      PRIMARY KEY (opening_id, athlete_id)
    )
    """
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement())(_.executeUpdate(createSql))
    ()
  }
