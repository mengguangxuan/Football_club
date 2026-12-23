package services.athlete.tables.InitialRatingTable

import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.athlete.objects.apiTypes.RatingImport

private[athlete] object InitialRatingTable:
  private val insertSql = """
    INSERT INTO athlete_initial_ratings
      (opening_id, athlete_id, season_start, name, position, age, model, stats_season,
       source, minutes, competition, attributes)
    VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
    """

  def insert(c: Connection, openingId: String, ratings: RatingImport): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      ratings.players.foreach { player =>
        q.setString(1, openingId)
        q.setString(2, player.athleteId.value)
        q.setInt(3, ratings.seasonStart)
        q.setString(4, player.name)
        q.setString(5, player.position)
        q.setObject(6, player.age.map(Int.box).orNull)
        q.setString(7, ratings.model)
        q.setInt(8, ratings.statsSeason)
        q.setString(9, player.source.toString)
        q.setInt(10, player.minutes)
        q.setObject(11, player.competition.map(Int.box).orNull)
        q.setString(12, player.attributes.asJson.noSpaces)
        q.addBatch()
      }
      q.executeBatch()
      ()
    }
  }
