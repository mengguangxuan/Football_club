package services.career.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId, CareerSnapshot}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class GetWorldMessage(worldId: CareerId, revision: Option[Long]) extends APIMessage[Either[CareerError, CareerSnapshot]]:
  override def plan(connection: Connection): IO[Either[CareerError, CareerSnapshot]] =
    val frame = revision.fold(WorldFrameTable.latest(connection, worldId))(WorldFrameTable.atRevision(connection, worldId, _))
    frame.map(_.toRight(CareerError.Missing("World frame not found"))).recover {
      case error: io.circe.DecodingFailure if error.message == services.matches.objects.DetailedMatch.incompatible =>
        Left(CareerError.InvalidState(error.message))
      case failure: io.circe.DecodingFailure if failure.history.exists {
        case io.circe.CursorOp.DownField("tactics" | "tactic") => true
        case _ => false
      } => Left(CareerError.InvalidState("存档中的战术格式不兼容。请保留原库并用原版本读取，或使用新库开局。"))
    }

object GetWorldMessage:
  given Encoder[GetWorldMessage] = deriveEncoder
  given Decoder[GetWorldMessage] = deriveDecoder
