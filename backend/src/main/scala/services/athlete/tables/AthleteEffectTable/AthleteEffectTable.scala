package services.athlete.tables.AthleteEffectTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import services.athlete.objects.AthleteId
import services.matches.objects.MatchId
import services.timeline.objects.WriteStep

private[athlete] object AthleteEffectTable:
  private val claimMatchSql = """
    INSERT INTO athlete_effects(world_id,source_kind,source_id,athlete_id,revision)
    VALUES(?,'match',?,?,?) ON CONFLICT DO NOTHING
    """
  def claimMatch(c: Connection, step: WriteStep, id: MatchId, players: Set[AthleteId]): IO[Boolean] = IO.blocking {
    Using.resource(c.prepareStatement(claimMatchSql)) { stmt =>
      players.forall { player =>
        stmt.setString(1, step.at.worldId.value)
        stmt.setString(2, id.value)
        stmt.setString(3, player.value)
        stmt.setLong(4, step.at.revision)
        stmt.executeUpdate() == 1
      }
    }
  }
