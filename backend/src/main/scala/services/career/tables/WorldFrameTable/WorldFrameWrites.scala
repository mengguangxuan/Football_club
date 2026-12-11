package services.career.tables.WorldFrameTable

import cats.effect.IO
import io.circe.Json
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CareerId, CareerSnapshot, CareerState}
import services.career.objects.CareerError.*
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}

private[WorldFrameTable] object WorldFrameWrites:
  def write(
    connection: Connection, write: WorldWrite, request: Json
  )(transition: CareerState => Either[CareerError, CareerChange]): IO[Either[CareerError, WorldUpdate]] =
    this.write(connection, write, request, identity)(transition)

  def write(
    connection: Connection, write: WorldWrite, request: Json, normalizeStoredRequest: String => String
  )(transition: CareerState => Either[CareerError, CareerChange]): IO[Either[CareerError, WorldUpdate]] =
    commitChanges(connection, write, request, normalizeStoredRequest)(state =>
      IO.delay(transition(state).map(change => Vector(change) -> ())))((_, _) => IO.unit)

  def writeSteps(
    connection: Connection, write: WorldWrite, request: Json
  )(transition: CareerState => IO[Either[CareerError, Vector[CareerChange]]]): IO[Either[CareerError, WorldUpdate]] =
    writeChanges(connection, write, request)(state =>
      transition(state).map(_.map(_ -> ())))((_, _) => IO.unit)

  def writeChanges[A](
    connection: Connection, write: WorldWrite, request: Json
  )(transition: CareerState => IO[Either[CareerError, (Vector[CareerChange], A)]])
   (afterPersist: (Long, A) => IO[Unit]): IO[Either[CareerError, WorldUpdate]] =
    commitChanges(connection, write, request, identity)(transition)(afterPersist)

  private def commitChanges[A](
    connection: Connection, write: WorldWrite, request: Json, normalizeStoredRequest: String => String
  )(transition: CareerState => IO[Either[CareerError, (Vector[CareerChange], A)]])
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

  def create(connection: Connection, worldId: CareerId, operationId: String, request: Json)(
    initialize: => IO[Either[CareerError, CareerState]]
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
              initialize.flatMap {
                case Left(error) => IO.pure(Left(error))
                case Right(state) =>
                  val created = CareerChange(state, Vector(CareerEvent.Created))
                  persist(connection, worldId, operationId, key, 0, Vector(created))
              }
          }
      }

  private def validOperation(id: CareerId, operationId: String): Boolean =
    id.value.trim.nonEmpty && id.value.length <= 128 && operationId.trim.nonEmpty && operationId.length <= 128

  private def replay(previous: String, current: String, result: WorldUpdate): Either[CareerError, WorldUpdate] =
    Either.cond(previous == current, result, Conflict("Operation ID already belongs to another request"))

  private def persist(connection: Connection, id: CareerId, operationId: String, key: String, first: Long,
    steps: Vector[CareerChange]
  ): IO[Either[CareerError, WorldUpdate]] =
    val frames = steps.zipWithIndex.map { (change, index) =>
      CareerSnapshot(first + index, change.events, change.state)
    }
    val update = WorldUpdate(id, frames.last.revision, frames.flatMap(_.events))
    WorldFrameTable.append(connection, id, frames, operationId, key, update).as(Right(update))
