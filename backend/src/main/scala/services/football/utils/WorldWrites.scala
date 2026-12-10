package services.football.utils

import cats.effect.IO
import io.circe.Json
import java.sql.Connection
import services.football.objects.*
import services.football.objects.CareerError.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.tables.MatchEngineStateTable.MatchEngineStateTable
import services.football.tables.MatchPlaybackTable.MatchPlaybackTable
import services.football.tables.WorldFrameTable.WorldFrameTable

private[football] object WorldWrites:
  private[football] def apply(
    connection: Connection, write: WorldWrite, request: Json, normalizeStoredRequest: String => String = identity
  )(transition: CareerState => Either[CareerError, Vector[(CareerState, CareerEvent)]]): IO[Either[CareerError, WorldUpdate]] =
    withEvents(connection, write, request, normalizeStoredRequest)(state =>
      transition(state).map(_.map { case (after, event) => after -> Vector(event) }))

  private[football] def withEvents(
    connection: Connection, write: WorldWrite, request: Json, normalizeStoredRequest: String => String = identity
  )(transition: CareerState => Either[CareerError, Vector[(CareerState, Vector[CareerEvent])]]): IO[Either[CareerError, WorldUpdate]] =
    writeChanges(connection, write, request, normalizeStoredRequest)(state =>
      IO.delay(transition(state).map(_ -> ())))((_, _) => IO.unit)

  private[football] def withMatchPlayback(connection: Connection, write: WorldWrite, request: Json, matchId: MatchId):
    IO[Either[CareerError, WorldUpdate]] =
    writeChanges(connection, write, request, identity) { state =>
      MatchEngineStateTable.read(connection, write.worldId, matchId).flatMap { snapshot =>
        MatchRules.advance(state, matchId, snapshot).map(_.map { (step, playback, saved) =>
          Vector(step) -> (playback -> saved)
        })
      }
    } { (revision, extra) =>
      val (playback, snapshot) = extra
      MatchPlaybackTable.append(connection, write.worldId, matchId, revision, playback) *>
        MatchEngineStateTable.save(connection, write.worldId, matchId, snapshot)
    }

  private def writeChanges[A](
    connection: Connection, write: WorldWrite, request: Json, normalizeStoredRequest: String => String
  )(transition: CareerState => IO[Either[CareerError, (Vector[(CareerState, Vector[CareerEvent])], A)]])
   (afterPersist: (Long, A) => IO[Unit]): IO[Either[CareerError, WorldUpdate]] =
    if !validOperation(write.worldId, write.operationId) then IO.pure(Left(InvalidInput("Invalid world or operation ID")))
    else
      val key = request.noSpaces
      WorldFrameTable.operation(connection, write.worldId, write.operationId).flatMap {
        case Some((previous, receipt)) => IO.pure(replay(normalizeStoredRequest(previous), key, receipt))
        case None =>
          WorldFrameTable.latest(connection, write.worldId).flatMap {
            case None => IO.pure(Left(Missing("World not found")))
            case Some(frame) if frame.revision != write.expectedRevision =>
              IO.pure(Left(Conflict(s"Expected revision does not match current revision ${frame.revision}")))
            case Some(frame) =>
              transition(frame.state).flatMap {
                case Left(error) => IO.pure(Left(error))
                case Right((steps, extra)) =>
                  persist(connection, write.worldId, write.operationId, key, frame.revision + 1, steps).flatTap {
                    case Right(update) => afterPersist(update.revision, extra)
                    case Left(_) => IO.unit
                  }
              }
          }
      }

  private[football] def create(
    connection: Connection, worldId: CareerId, operationId: String, request: Json, setup: CareerSetup
  ): IO[Either[CareerError, WorldUpdate]] =
    if !validOperation(worldId, operationId) then IO.pure(Left(InvalidInput("Invalid world or operation ID")))
    else
      val key = request.noSpaces
      WorldFrameTable.operation(connection, worldId, operationId).flatMap {
        case Some((previous, receipt)) => IO.pure(replay(previous, key, receipt))
        case None =>
          WorldFrameTable.latest(connection, worldId).flatMap {
            case Some(_) => IO.pure(Left(Conflict("World already exists")))
            case None =>
              WorldRules.setup(setup) match
                case Left(error) => IO.pure(Left(error))
                case Right(state) =>
                  persist(connection, worldId, operationId, key, 0, Vector(state -> Vector(CareerEvent.Created)))
          }
      }

  private def validOperation(id: CareerId, operationId: String): Boolean =
    id.value.trim.nonEmpty && id.value.length <= 128 && operationId.trim.nonEmpty && operationId.length <= 128

  private def replay(previous: String, current: String, result: WorldUpdate): Either[CareerError, WorldUpdate] =
    Either.cond(previous == current, result, Conflict("Operation ID already belongs to another request"))

  private def persist(connection: Connection, id: CareerId, operationId: String, key: String, first: Long,
    steps: Vector[(CareerState, Vector[CareerEvent])]
  ): IO[Either[CareerError, WorldUpdate]] =
    val frames = steps.zipWithIndex.map { case ((state, events), index) =>
      CareerSnapshot(first + index, events, state)
    }
    val update = WorldUpdate(id, frames.last.revision, frames.flatMap(_.events))
    WorldFrameTable.append(connection, id, frames, operationId, key, update).as(Right(update))
