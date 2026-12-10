package services.career.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId, CareerTimeline}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class GetWorldHistoryMessage(worldId: CareerId, after: Long, limit: Int) extends APIMessage[Either[CareerError, CareerTimeline]]:
  override def plan(connection: Connection): IO[Either[CareerError, CareerTimeline]] =
    if after < -1 || limit < 1 || limit > 100 then IO.pure(Left(CareerError.InvalidInput("Invalid history range")))
    else WorldFrameTable.latest(connection, worldId).flatMap {
      case None => IO.pure(Left(CareerError.Missing("World not found")))
      case Some(_) => WorldFrameTable.history(connection, worldId, after, limit).map(frames => Right(CareerTimeline(worldId, frames)))
    }

object GetWorldHistoryMessage:
  given Encoder[GetWorldHistoryMessage] = deriveEncoder
  given Decoder[GetWorldHistoryMessage] = deriveDecoder
