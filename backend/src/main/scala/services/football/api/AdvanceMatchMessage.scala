package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.football.utils.WorldWrites
import services.system.api.APIMessage

final case class AdvanceMatchMessage(
  write: WorldWrite,
  matchId: MatchId
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldWrites.withMatchPlayback(connection, write, request, matchId)

object AdvanceMatchMessage:
  given Encoder[AdvanceMatchMessage] = deriveEncoder
  given Decoder[AdvanceMatchMessage] = deriveDecoder
