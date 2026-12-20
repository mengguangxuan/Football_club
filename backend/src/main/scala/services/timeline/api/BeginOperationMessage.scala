package services.timeline.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.CareerError.*
import services.system.api.APIMessage
import io.circe.Json
import io.circe.syntax.*
import java.time.Instant
import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.util.HexFormat
import services.career.objects.apiTypes.WorldWrite
import services.timeline.objects.{Operation, ReadAt, TimelineCommand}
import services.timeline.tables.OperationTable.OperationTable
import services.timeline.tables.TimelineHeadTable.TimelineHeadTable

/** Called after authorization. The caller supplies a typed command's canonical payload, never a token. */
final case class BeginOperationMessage(write: WorldWrite, actor: String, command: TimelineCommand,
    payload: Json, openingAt: Option[Instant] = None) extends APIMessage[Either[CareerError, Operation]]:
  def plan(connection: Connection): IO[Either[CareerError, Operation]] =
    val canonical = Json.obj("actor" -> actor.asJson, "command" -> command.toString.asJson, "write" -> write.asJson,
      "payload" -> payload, "openingAt" -> openingAt.asJson).noSpacesSortKeys
    // Keep the idempotency key small even for a full season opening.
    val key = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(UTF_8)))
    def pending(at: ReadAt) =
      new Operation.Pending(write, at, key, connection, command == TimelineCommand.AdvanceWorld)
    if !List(write.worldId.value, write.operationId).forall(s => s.trim.nonEmpty && s.length <= 128) ||
        (command == TimelineCommand.CreateCareer) != openingAt.isDefined || actor.trim.isEmpty || write.expectedRevision < -1 ||
        (write.expectedRevision == -1) != openingAt.isDefined then
      IO.pure(Left(InvalidInput("Invalid operation")))
    else IO.blocking(connection.getAutoCommit).flatMap {
      case true => IO.pure(Left(InvalidState("A transaction is required")))
      case false => OperationTable.find(connection, write).flatMap {
        case Some((previous, receipt)) =>
          IO.pure(Either.cond(previous == key, Operation.Replay(receipt), Conflict("Operation ID already used")))
        case None => TimelineHeadTable.current(connection, write.worldId).flatMap {
          case Some(at) if at.revision == write.expectedRevision && at.revision >= 0 =>
            IO.pure(Right(pending(at)))
          case Some(_) => IO.pure(Left(Conflict("Stale or duplicate operation")))
          case None => openingAt match
            case None => IO.pure(Left(Missing("Unknown timeline")))
            case Some(start) =>
              IO.pure(Right(pending(ReadAt(write.worldId, -1, start))))
        }
      }
    }
