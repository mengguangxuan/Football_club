package services.timeline.tables.TimelineEventTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.career.objects.{CareerEvent, CareerId}
import services.career.objects.CareerEvent.*
import services.timeline.objects.WriteStep
import services.squad.objects.TeamId
import services.dressingroom.objects.AthleteAction

private[timeline] object TimelineEventTable:
  private val insertSql = """
    INSERT INTO timeline_events(world_id,revision,seq,kind,team_id,athlete_id,match_id,payload)
    VALUES (?,?,?,?,?,?,?,?)
    """
  def append(c: Connection, step: WriteStep, events: Vector[CareerEvent]): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(insertSql)) { q =>
      events.zipWithIndex.foreach { (event, index) =>
        q.setString(1, step.at.worldId.value)
        q.setLong(2, step.at.revision)
        q.setInt(3, index)
        q.setString(4, event.productPrefix)
        (5 to 7).foreach(i => q.setNull(i, java.sql.Types.VARCHAR))
        event match
          case AthleteTransferred(id, team) =>
            q.setString(5, team.value)
            q.setString(6, id.value)
          case BudgetDecided(team) => q.setString(5, team.value)
          case TransferDiscussed(team, id) =>
            q.setString(5, team.value)
            q.setString(6, id.value)
          case CoachAppointed(team, _) => q.setString(5, team.value)
          case RelationshipsChanged(team) => q.setString(5, team.value)
          case TeamMeetingHeld(team, _) => q.setString(5, team.value)
          case PlayerRequestChanged(team, id, _, _, _) =>
            q.setString(5, team.value)
            q.setString(6, id.value)
          case ConversationRecorded(team, id) =>
            q.setString(5, team.value)
            q.setString(6, id.value)
          case MatchScheduled(id) => q.setString(7, id.value)
          case MatchStarted(id) => q.setString(7, id.value)
          case MatchChanged(id) => q.setString(7, id.value)
          case MatchFinished(id) => q.setString(7, id.value)
          case AthleteActed(action) =>
            q.setString(5, action.teamId.value)
            q.setString(6, action.athleteId.value)
          case Created | MarketExpanded | CalendarAdvanced | SeasonAdded(_) | TacticSaved(_, _) | TrainingScheduled(_) | TrainingCompleted(_) => ()
        q.setString(8, event.asJson.noSpaces)
        q.addBatch()
      }
      q.executeBatch()
      ()
    }
  }

  private val listSql = """
    SELECT revision,payload FROM timeline_events WHERE world_id=? AND revision>? AND revision<=?
    ORDER BY revision,seq
    """
  def list(c: Connection, world: CareerId, after: Long, through: Long): IO[Vector[(Long, CareerEvent)]] = IO.blocking {
    Using.resource(c.prepareStatement(listSql)) { q =>
      q.setString(1, world.value)
      q.setLong(2, after)
      q.setLong(3, through)
      Using.resource(q.executeQuery()) { rows =>
        val events = Vector.newBuilder[(Long, CareerEvent)]
        while rows.next() do events += rows.getLong(1) -> decode[CareerEvent](rows.getString(2)).fold(throw _, identity)
        events.result()
      }
    }
  }

  private val actionsSql = """
    SELECT json_extract(payload,'$.AthleteActed.action') FROM timeline_events
    WHERE world_id=? AND kind='AthleteActed' AND team_id=?
      AND (?=0 OR json_type(payload,'$.AthleteActed.action.kind.SpeakPublicly') IS NOT NULL)
    ORDER BY revision DESC,seq DESC LIMIT 20
    """
  def athleteActions(c: Connection, world: CareerId, team: TeamId, publicOnly: Boolean): IO[Vector[AthleteAction]] = IO.blocking {
    Using.resource(c.prepareStatement(actionsSql)) { q =>
      q.setString(1, world.value)
      q.setString(2, team.value)
      q.setBoolean(3, publicOnly)
      Using.resource(q.executeQuery()) { rows =>
        val actions = Vector.newBuilder[AthleteAction]
        while rows.next() do actions += decode[AthleteAction](rows.getString(1)).fold(throw _, identity)
        actions.result()
      }
    }
  }
