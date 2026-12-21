package services.career.api

import cats.effect.IO
import cats.syntax.all.*
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerId, CareerSetup}
import services.career.objects.apiTypes.WorldUpdate
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.career.utils.WorldRules
import services.system.api.APIMessage

final case class CreateWorldMessage(
  worldId: CareerId,
  operationId: String,
  setup: CareerSetup
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.create(connection, worldId, operationId, request) {
      WorldRules.setup(connection, setup).flatMap(_.traverse(WorldRules.initializeRelationships(connection, _)))
    }

object CreateWorldMessage:
  given Encoder[CreateWorldMessage] = deriveEncoder
  given Decoder[CreateWorldMessage] = deriveDecoder
