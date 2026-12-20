package services.matches.tables.MatchReplayTable

import services.matches.objects.TimelineFactCodec.given

import cats.effect.IO
import services.career.objects.{CareerId, CareerSnapshot}
import services.matches.objects.{DetailedMatch, Timed, TimelineFact, MatchFrame, MatchId, MatchState}
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.collection.mutable
import scala.util.Using

object MatchReplayTable:
  private val endsSql = """
    SELECT match_id, MAX(event_end), MAX(frame_end)
    FROM football_match_replay_chunks WHERE world_id = ? GROUP BY match_id
    """

  private val appendSql = """
    INSERT INTO football_match_replay_chunks(world_id, revision, match_id, event_end, frame_end, events, frames)
    VALUES (?, ?, ?, ?, ?, ?, ?)
    """

  private def hasLegacy(snapshots: Vector[CareerSnapshot]): Boolean =
    snapshots.exists(_.state.matches.exists(m => detail(m.state).exists(_.manager.isEmpty)))

  def append(connection: Connection, id: CareerId, snapshots: Vector[CareerSnapshot]): IO[Unit] =
    if !hasLegacy(snapshots) then IO.unit else appendLegacy(connection, id, snapshots)

  private def appendLegacy(connection: Connection, id: CareerId, snapshots: Vector[CareerSnapshot]): IO[Unit] = IO.blocking {
    val ends = mutable.Map.empty[MatchId, (Int, Int)]
    Using.resource(connection.prepareStatement(endsSql)) { statement =>
      statement.setString(1, id.value)
      Using.resource(statement.executeQuery()) { rows =>
        while rows.next() do ends(MatchId(rows.getString(1))) = (rows.getInt(2), rows.getInt(3))
      }
    }
    Using.resource(connection.prepareStatement(appendSql)) { statement =>
      snapshots.foreach { snapshot =>
        snapshot.state.matches.foreach { fixture =>
          detail(fixture.state).filter(_.manager.isEmpty).foreach { replay =>
            val (eventEnd, frameEnd) = ends.getOrElse(fixture.id, (0, 0))
            require(replay.events.size >= eventEnd && replay.frames.size >= frameEnd, "Match replay cannot shrink")
            if replay.events.size > eventEnd || replay.frames.size > frameEnd then
              statement.setString(1, id.value)
              statement.setLong(2, snapshot.revision)
              statement.setString(3, fixture.id.value)
              statement.setInt(4, replay.events.size)
              statement.setInt(5, replay.frames.size)
              statement.setString(6, replay.events.drop(eventEnd).asJson.noSpaces)
              statement.setString(7, replay.frames.drop(frameEnd).asJson.noSpaces)
              statement.addBatch()
              ends(fixture.id) = (replay.events.size, replay.frames.size)
          }
        }
      }
      statement.executeBatch()
      ()
    }
  }

  private val throughSql = """
    SELECT revision, match_id, events, frames
    FROM football_match_replay_chunks WHERE world_id = ? AND revision <= ? ORDER BY revision
    """

  def restore(connection: Connection, id: CareerId, snapshots: Vector[CareerSnapshot]): IO[Vector[CareerSnapshot]] = IO.blocking {
    if !hasLegacy(snapshots) then snapshots
    else Using.resource(connection.prepareStatement(throughSql)) { statement =>
      statement.setString(1, id.value)
      statement.setLong(2, snapshots.last.revision)
      Using.resource(statement.executeQuery()) { rows =>
        val replays = mutable.Map.empty[MatchId, (Vector[Timed[TimelineFact]], Vector[MatchFrame])]
        var hasChunk = rows.next()
        snapshots.map { snapshot =>
          while hasChunk && rows.getLong(1) <= snapshot.revision do
            val matchId = MatchId(rows.getString(2))
            val (events, frames) = replays.getOrElse(matchId, (Vector.empty, Vector.empty))
            val moreEvents = decode[Vector[Timed[TimelineFact]]](rows.getString(3)).fold(throw _, identity)
            val moreFrames = decode[Vector[MatchFrame]](rows.getString(4)).fold(throw _, identity)
            replays(matchId) = (events ++ moreEvents, frames ++ moreFrames)
            hasChunk = rows.next()
          mapReplays(snapshot) { (matchId, replay) =>
            replays.get(matchId).filter(_ => replay.manager.isEmpty).fold(replay) { case (events, frames) =>
              replay.copy(events = events, frames = frames)
            }
          }
        }
      }
    }
  }

  private def detail(state: MatchState): Option[DetailedMatch] = state match
    case MatchState.Playing(replay) => Some(replay)
    case MatchState.Finished(_, replay) => replay
    case MatchState.Scheduled => None

  private def mapReplays(snapshot: CareerSnapshot)(map: (MatchId, DetailedMatch) => DetailedMatch): CareerSnapshot =
    val matches = snapshot.state.matches.map { fixture =>
      fixture.state match
        case MatchState.Playing(replay) =>
          fixture.copy(state = MatchState.Playing(map(fixture.id, replay)))
        case MatchState.Finished(result, Some(replay)) =>
          fixture.copy(state = MatchState.Finished(result, Some(map(fixture.id, replay))))
        case _ => fixture
    }
    snapshot.copy(state = snapshot.state.copy(matches = matches))
