package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.utils.{TrainingRules, WorldWrites}
import services.system.api.APIMessage

final case class AdvanceWorldMessage(
  write: WorldWrite,
  target: java.time.Instant
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldWrites.withEvents(connection, write, request)(state => TrainingRules.advance(state, target))

object AdvanceWorldMessage:
  given Encoder[AdvanceWorldMessage] = deriveEncoder
  given Decoder[AdvanceWorldMessage] = deriveDecoder
