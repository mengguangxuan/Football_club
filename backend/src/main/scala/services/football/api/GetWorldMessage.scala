package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.football.objects.*
import services.football.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class GetWorldMessage(worldId: WorldId, revision: Option[Long]) extends APIMessage[Either[WorldError, WorldFrame]]:
  override def plan(connection: Connection): IO[Either[WorldError, WorldFrame]] =
    val frame = revision.fold(WorldFrameTable.latest(connection, worldId))(WorldFrameTable.atRevision(connection, worldId, _))
    frame.map(_.toRight(WorldError.Missing("World frame not found")))

object GetWorldMessage:
  given Encoder[GetWorldMessage] = deriveEncoder
  given Decoder[GetWorldMessage] = deriveDecoder
