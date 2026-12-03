package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.football.objects.*
import services.football.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class GetWorldHistoryMessage(worldId: WorldId, after: Long, limit: Int) extends APIMessage[Either[WorldError, WorldTimeline]]:
  override def plan(connection: Connection): IO[Either[WorldError, WorldTimeline]] =
    if after < -1 || limit < 1 || limit > 100 then IO.pure(Left(WorldError.InvalidInput("Invalid history range")))
    else WorldFrameTable.latest(connection, worldId).flatMap {
      case None => IO.pure(Left(WorldError.Missing("World not found")))
      case Some(_) => WorldFrameTable.history(connection, worldId, after, limit).map(frames => Right(WorldTimeline(worldId, frames)))
    }

object GetWorldHistoryMessage:
  given Encoder[GetWorldHistoryMessage] = deriveEncoder
  given Decoder[GetWorldHistoryMessage] = deriveDecoder
