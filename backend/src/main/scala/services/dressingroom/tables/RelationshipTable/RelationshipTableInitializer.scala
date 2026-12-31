package services.dressingroom.tables.RelationshipTable

import cats.effect.IO
import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.athlete.objects.AthleteId
import services.dressingroom.objects.{Relationship, RelationshipPerson}
import services.dressingroom.utils.RelationshipRules
import services.squad.objects.TeamId

private[dressingroom] object RelationshipTableInitializer:
  private val schema = """
    CREATE TABLE IF NOT EXISTS relationship_scores (
      world_id TEXT NOT NULL, team_id TEXT NOT NULL, revision INTEGER NOT NULL, payload TEXT NOT NULL,
      PRIMARY KEY(world_id,team_id,revision))
    """
  private val legacySql = "SELECT 1 FROM sqlite_master WHERE type='table' AND name='relationship_versions'"
  def initialize(c: Connection): IO[Unit] = IO.blocking {
    Using.resource(c.createStatement()) { stmt =>
      stmt.executeUpdate(schema)
      if Using.resource(stmt.executeQuery(legacySql))(_.next()) then migrate(c)
    }
  }

  // Preserve the original snapshots. An interrupted import can resume without overwriting new scores.
  private val pendingSql = """
    SELECT world_id,team_id,revision,payload FROM relationship_versions AS old
    WHERE NOT EXISTS (SELECT 1 FROM relationship_scores AS s
      WHERE s.world_id=old.world_id AND s.team_id=old.team_id AND s.revision=old.revision)
    """
  private val migrateSql = """
    INSERT INTO relationship_scores(world_id,team_id,revision,payload) VALUES(?,?,?,?)
    ON CONFLICT(world_id,team_id,revision) DO NOTHING
    """
  private def migrate(c: Connection): Unit =
    Using.resource(c.prepareStatement(migrateSql)) { insert =>
      Using.resource(c.createStatement()) { stmt =>
        Using.resource(stmt.executeQuery(pendingSql)) { rows =>
          while rows.next() do
            val team = TeamId(rows.getString(2))
            val items = convert(rows.getString(4))
            RelationshipTable.validate(team, items)
            insert.setString(1, rows.getString(1))
            insert.setString(2, team.value)
            insert.setLong(3, rows.getLong(3))
            insert.setString(4, items.asJson.noSpaces)
            insert.addBatch()
        }
      }
      insert.executeBatch()
      ()
    }

  private def convert(payload: String): Vector[Relationship] =
    val entries = decode[Vector[Json]](payload).fold(throw _, identity).map { json =>
      val cursor = json.hcursor
      val team = cursor.get[TeamId]("teamId").fold(throw _, identity)
      val from = cursor.get[RelationshipPerson]("from").orElse(
        cursor.get[AthleteId]("from").map(RelationshipPerson.Player.apply)).fold(throw _, identity)
      val to = cursor.get[RelationshipPerson]("to").fold(throw _, identity)
      val kind = cursor.downField("kind")
      val numeric = kind.downField("Score").get[Int]("value").toOption
      val score = numeric.getOrElse {
        kind.keys.flatMap(_.headOption) match
          case Some("Rivalry") => RelationshipRules.initialCompetition
          case Some("Following" | "Mentorship" | "Trust") => RelationshipRules.initialSupport
          case Some("PlayingTimeGrievance" | "TacticalDisagreement" | "PerceivedFavoritism") => -5
          case Some("Distrust" | "DisciplinaryTension") => -10
          case Some("PersonalConflict") => -20
          case _ => throw new IllegalArgumentException("未知的旧关系记录，已保留原表")
      }
      Relationship(team, from, to, score) -> numeric.isDefined
    }
    // Prefer actual scores, then the strongest tag. Never count one dispute twice.
    entries.sortBy { (r, explicit) => (!explicit, -r.score.abs, r.score) }
      .distinctBy { (r, _) => (r.teamId, r.from, r.to) }.map(_._1)
