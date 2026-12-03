package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import java.time.Instant
import services.football.objects.{CareerError, CareerSnapshot, CareerId}
import services.football.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class GetWorldAtTimeMessage(worldId: CareerId, at: Instant) extends APIMessage[Either[CareerError, CareerSnapshot]]:
  override def plan(connection: Connection): IO[Either[CareerError, CareerSnapshot]] =
    WorldFrameTable.latest(connection, worldId).flatMap {
      case None => IO.pure(Left(CareerError.Missing("World not found")))
      case Some(latest) if at.isAfter(latest.state.at) =>
        IO.pure(Left(CareerError.InvalidInput("Requested time has not been simulated")))
      case Some(_) =>
        WorldFrameTable.atTime(connection, worldId, at)
          .map(_.toRight(CareerError.Missing("World frame not found at that time")))
    }

object GetWorldAtTimeMessage:
  given Encoder[GetWorldAtTimeMessage] = deriveEncoder
  given Decoder[GetWorldAtTimeMessage] = deriveDecoder
