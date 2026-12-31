package services.athlete.tables.InitialRatingTable

import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.athlete.objects.{Athlete, AthleteAttributes, AthleteCondition, AthleteId, AthleteProfile, PositionProficiency}
import services.athlete.objects.Position.*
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

  private val marketPlayersSql = """
    SELECT athlete_id,name,position,attributes FROM athlete_initial_ratings
    WHERE opening_id=? AND athlete_id IN (SELECT value FROM json_each(?)) ORDER BY athlete_id
    """
  def marketPlayers(c: Connection, opening: String, ids: Set[AthleteId]): IO[Vector[Athlete]] = IO.blocking {
    val positions = Map("Goalkeeper" -> Vector(Goalkeeper), "Defender" -> Vector(CentreBack, FullBack),
      "Midfielder" -> Vector(CentralMidfield, DefensiveMidfield, AttackingMidfield),
      "Attacker" -> Vector(Striker, Winger))
    Using.resource(c.prepareStatement(marketPlayersSql)) { q =>
      q.setString(1, opening)
      q.setString(2, ids.asJson.noSpaces)
      Using.resource(q.executeQuery()) { rows =>
        val players = Vector.newBuilder[Athlete]
        while rows.next() do
          val roles = positions(rows.getString(3)).zipWithIndex.map((p, i) => PositionProficiency(p, 85 - 7 * i))
          val profile = AthleteProfile(rows.getString(2), None, None, roles, Set.empty)
          val attributes = io.circe.parser.decode[AthleteAttributes](rows.getString(4)).fold(throw _, identity)
          players += Athlete(AthleteId(rows.getString(1)), profile, attributes, AthleteCondition(90, None))
        players.result()
      }
    }
  }
