package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.WorldUpdate
import services.football.utils.WorldWrites
import services.system.api.APIMessage

final case class CreateWorldMessage(
  worldId: CareerId,
  operationId: String,
  setup: CareerSetup
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldWrites.create(connection, worldId, operationId, request, setup)

object CreateWorldMessage:
  given Encoder[CreateWorldMessage] = deriveEncoder
  given Decoder[CreateWorldMessage] = deriveDecoder
