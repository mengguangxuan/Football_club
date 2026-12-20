package services.career.tables.WorldFrameTable

import cats.effect.IO
import io.circe.Decoder
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.{Connection, ResultSet}
import java.time.Instant
import scala.util.Using
import services.career.objects.{CareerId, CareerSnapshot}
import services.dressingroom.objects.AthleteAction
import services.matches.objects.{DetailedMatch, MatchState}
import services.squad.objects.TeamId
import services.career.objects.apiTypes.WorldUpdate
import services.matches.tables.MatchReplayTable.MatchReplayTable

object WorldFrameTable:
  export WorldFrameWrites.{create, write, writeChanges, writeSteps}

  private val existsSql = "SELECT 1 FROM football_world_frames WHERE world_id = ? LIMIT 1"

  def exists(connection: Connection, id: CareerId): IO[Boolean] = IO.blocking {
    Using.resource(connection.prepareStatement(existsSql)) { statement =>
      statement.setString(1, id.value)
      Using.resource(statement.executeQuery())(_.next())
    }
  }

  private val latestSql = """
    SELECT payload FROM football_world_frames WHERE world_id = ? ORDER BY revision DESC LIMIT 1
    """

  def latest(connection: Connection, id: CareerId): IO[Option[CareerSnapshot]] = IO.blocking {
    Using.resource(connection.prepareStatement(latestSql)) { statement =>
      statement.setString(1, id.value)
      Using.resource(statement.executeQuery())(readFrame)
    }
  }.flatMap(snapshot => MatchReplayTable.restore(connection, id, snapshot.toVector).map(_.headOption))

  private val atRevisionSql = """
    SELECT payload FROM football_world_frames WHERE world_id = ? AND revision = ?
    """

  def atRevision(connection: Connection, id: CareerId, revision: Long): IO[Option[CareerSnapshot]] = IO.blocking {
    Using.resource(connection.prepareStatement(atRevisionSql)) { statement =>
      statement.setString(1, id.value)
      statement.setLong(2, revision)
      Using.resource(statement.executeQuery())(readFrame)
    }
  }.flatMap(snapshot => MatchReplayTable.restore(connection, id, snapshot.toVector).map(_.headOption))

  private val atTimeSql = """
    SELECT payload FROM football_world_frames
    WHERE world_id = ? AND (world_second, world_nano) <= (?, ?)
    ORDER BY world_second DESC, world_nano DESC, revision DESC LIMIT 1
    """

  def atTime(connection: Connection, id: CareerId, at: Instant): IO[Option[CareerSnapshot]] = IO.blocking {
    Using.resource(connection.prepareStatement(atTimeSql)) { statement =>
      statement.setString(1, id.value)
      statement.setLong(2, at.getEpochSecond)
      statement.setInt(3, at.getNano)
      Using.resource(statement.executeQuery())(readFrame)
    }
  }.flatMap(snapshot => MatchReplayTable.restore(connection, id, snapshot.toVector).map(_.headOption))

  private val historySql = """
    SELECT payload FROM football_world_frames WHERE world_id = ? AND revision > ? ORDER BY revision LIMIT ?
    """

  def history(connection: Connection, id: CareerId, after: Long, limit: Int): IO[Vector[CareerSnapshot]] = IO.blocking {
    Using.resource(connection.prepareStatement(historySql)) { statement =>
      statement.setString(1, id.value)
      statement.setLong(2, after)
      statement.setInt(3, limit)
      Using.resource(statement.executeQuery()) { rows =>
        val frames = Vector.newBuilder[CareerSnapshot]
        while rows.next() do frames += parse[CareerSnapshot](rows.getString(1))
        frames.result()
      }
    }
  }.flatMap(snapshots => MatchReplayTable.restore(connection, id, snapshots))

  private val athleteActionsSql = """
    SELECT json_extract(event.value, '$.AthleteActed.action') AS action
    FROM football_world_frames AS frame, json_each(frame.payload, '$.events') AS event
    WHERE frame.world_id = ? AND json_extract(event.value, '$.AthleteActed.action.teamId') = ?
      AND (? = 0 OR json_type(event.value, '$.AthleteActed.action.kind.SpeakPublicly') IS NOT NULL)
    ORDER BY frame.revision DESC, event.key DESC LIMIT 20
    """

  def athleteActions(connection: Connection, id: CareerId, team: TeamId, publicOnly: Boolean): IO[Vector[AthleteAction]] = IO.blocking {
    Using.resource(connection.prepareStatement(athleteActionsSql)) { statement =>
      statement.setString(1, id.value)
      statement.setString(2, team.value)
      statement.setBoolean(3, publicOnly)
      Using.resource(statement.executeQuery()) { rows =>
        val actions = Vector.newBuilder[AthleteAction]
        while rows.next() do actions += parse[AthleteAction](rows.getString("action"))
        actions.result()
      }
    }
  }

  private val operationSql = """
    SELECT request_key, receipt FROM football_world_frames WHERE world_id = ? AND operation_id = ?
    """

  def operation(connection: Connection, id: CareerId, operationId: String): IO[Option[(String, WorldUpdate)]] = IO.blocking {
    Using.resource(connection.prepareStatement(operationSql)) { statement =>
      statement.setString(1, id.value)
      statement.setString(2, operationId)
      Using.resource(statement.executeQuery()) { rows =>
        Option.when(rows.next())(rows.getString(1) -> parse[WorldUpdate](rows.getString(2)))
      }
    }
  }

  private val appendSql = """
    INSERT INTO football_world_frames(world_id, revision, world_second, world_nano, payload, operation_id, request_key, receipt)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
    """

  def append(connection: Connection, id: CareerId, frames: Vector[CareerSnapshot],
    operationId: String, requestKey: String, update: WorldUpdate
  ): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(appendSql)) { statement =>
      frames.zipWithIndex.foreach { (frame, index) =>
        val isLast = index == frames.size - 1
        statement.setString(1, id.value)
        statement.setLong(2, frame.revision)
        statement.setLong(3, frame.state.at.getEpochSecond)
        statement.setInt(4, frame.state.at.getNano)
        statement.setString(5, withoutReplay(frame).asJson.noSpaces)
        statement.setString(6, if isLast then operationId else null)
        statement.setString(7, if isLast then requestKey else null)
        statement.setString(8, if isLast then update.asJson.noSpaces else null)
        statement.addBatch()
      }
      statement.executeBatch()
      ()
    }
  } *> MatchReplayTable.append(connection, id, frames)

  private def withoutReplay(snapshot: CareerSnapshot): CareerSnapshot =
    def strip(detail: DetailedMatch): DetailedMatch = if detail.manager.isDefined then detail else detail.copy(events = Vector.empty, frames = Vector.empty)
    val matches = snapshot.state.matches.map { fixture =>
      fixture.state match
        case MatchState.Playing(detail) => fixture.copy(state = MatchState.Playing(strip(detail)))
        case MatchState.Finished(result, Some(detail)) => fixture.copy(state = MatchState.Finished(result, Some(strip(detail))))
        case _ => fixture
    }
    snapshot.copy(state = snapshot.state.copy(matches = matches))

  private def parse[A: Decoder](json: String): A = decode[A](json).fold(error => throw error, identity)

  private def readFrame(rows: ResultSet): Option[CareerSnapshot] =
    Option.when(rows.next())(parse[CareerSnapshot](rows.getString(1)))
