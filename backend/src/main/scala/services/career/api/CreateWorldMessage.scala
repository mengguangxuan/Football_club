package services.career.api

import cats.effect.IO
import cats.syntax.all.*
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerId, CareerSetup}
import services.career.objects.apiTypes.WorldUpdate
import services.career.objects.apiTypes.WorldWrite
import services.system.api.APIMessage

final case class CreateWorldMessage(
  worldId: CareerId,
  operationId: String,
  setup: CareerSetup
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    CreateVersionedCareerMessage(WorldWrite(worldId, -1, operationId), worldId.value, setup).plan(connection)

object CreateWorldMessage:
  given Encoder[CreateWorldMessage] = deriveEncoder
  given Decoder[CreateWorldMessage] = deriveDecoder
