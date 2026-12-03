package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import java.time.Instant
import services.football.objects.{WorldError, WorldFrame, WorldId}
import services.football.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class GetWorldAtTimeMessage(worldId: WorldId, at: Instant) extends APIMessage[Either[WorldError, WorldFrame]]:
  override def plan(connection: Connection): IO[Either[WorldError, WorldFrame]] =
    WorldFrameTable.latest(connection, worldId).flatMap {
      case None => IO.pure(Left(WorldError.Missing("World not found")))
      case Some(latest) if at.isAfter(latest.state.at) =>
        IO.pure(Left(WorldError.InvalidInput("Requested time has not been simulated")))
      case Some(_) =>
        WorldFrameTable.atTime(connection, worldId, at)
          .map(_.toRight(WorldError.Missing("World frame not found at that time")))
    }

object GetWorldAtTimeMessage:
  given Encoder[GetWorldAtTimeMessage] = deriveEncoder
  given Decoder[GetWorldAtTimeMessage] = deriveDecoder
