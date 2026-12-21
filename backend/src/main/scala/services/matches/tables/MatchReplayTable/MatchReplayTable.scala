package services.matches.tables.MatchReplayTable

import services.matches.objects.TimelineFactCodec.given

import cats.effect.IO
import services.career.objects.CareerId
import services.matches.objects.{Timed, TimelineFact, MatchFrame, MatchId}
import services.matches.objects.apiTypes.ArchivedReplay
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.collection.mutable
import scala.util.Using

private[matches] object MatchReplayTable:
  private val endsSql = """
    SELECT match_id, MAX(event_end), MAX(frame_end)
    FROM football_match_replay_chunks WHERE world_id = ? GROUP BY match_id
    """

  private val appendSql = """
    INSERT INTO football_match_replay_chunks(world_id, revision, match_id, event_end, frame_end, events, frames)
    VALUES (?, ?, ?, ?, ?, ?, ?)
    """

  def append(connection: Connection, id: CareerId, replays: Vector[ArchivedReplay]): IO[Unit] = IO.blocking {
    val ends = mutable.Map.empty[MatchId, (Int, Int)]
    Using.resource(connection.prepareStatement(endsSql)) { statement =>
      statement.setString(1, id.value)
      Using.resource(statement.executeQuery()) { rows =>
        while rows.next() do ends(MatchId(rows.getString(1))) = (rows.getInt(2), rows.getInt(3))
      }
    }
    Using.resource(connection.prepareStatement(appendSql)) { statement =>
      replays.foreach { replay =>
        val (eventEnd, frameEnd) = ends.getOrElse(replay.matchId, (0, 0))
        require(replay.events.size >= eventEnd && replay.frames.size >= frameEnd, "Match replay cannot shrink")
        if replay.events.size > eventEnd || replay.frames.size > frameEnd then
          statement.setString(1, id.value)
          statement.setLong(2, replay.revision)
          statement.setString(3, replay.matchId.value)
          statement.setInt(4, replay.events.size)
          statement.setInt(5, replay.frames.size)
          statement.setString(6, replay.events.drop(eventEnd).asJson.noSpaces)
          statement.setString(7, replay.frames.drop(frameEnd).asJson.noSpaces)
          statement.addBatch()
          ends(replay.matchId) = (replay.events.size, replay.frames.size)
      }
      statement.executeBatch()
      ()
    }
  }

  private val throughSql = """
    SELECT revision, match_id, events, frames
    FROM football_match_replay_chunks WHERE world_id = ? AND revision <= ? ORDER BY revision
    """

  def read(connection: Connection, id: CareerId, requests: Vector[(Long, MatchId)]): IO[Vector[ArchivedReplay]] = IO.blocking {
    Using.resource(connection.prepareStatement(throughSql)) { statement =>
      statement.setString(1, id.value)
      statement.setLong(2, requests.last._1)
      Using.resource(statement.executeQuery()) { rows =>
        val replays = mutable.Map.empty[MatchId, ArchivedReplay]
        val requested = requests.map(_._2).toSet
        var hasChunk = rows.next()
        requests.flatMap { (revision, fixture) =>
          while hasChunk && rows.getLong(1) <= revision do
            val matchId = MatchId(rows.getString(2))
            if requested(matchId) then
              val prior = replays.get(matchId)
              val events = decode[Vector[Timed[TimelineFact]]](rows.getString(3)).fold(throw _, identity)
              val frames = decode[Vector[MatchFrame]](rows.getString(4)).fold(throw _, identity)
              replays(matchId) = ArchivedReplay(rows.getLong(1), matchId,
                prior.fold(events)(_.events ++ events), prior.fold(frames)(_.frames ++ frames))
            hasChunk = rows.next()
          replays.get(fixture).map(_.copy(revision = revision))
        }
      }
    }
  }
