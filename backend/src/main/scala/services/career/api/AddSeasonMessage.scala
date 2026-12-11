package services.career.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CompetitionSeason}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.career.utils.WorldRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class AddSeasonMessage(
  write: WorldWrite,
  season: CompetitionSeason
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.write(connection, write, request) { state =>
      WorldRules.addSeason(state, season)
        .map(next => CareerChange(next, Vector(CareerEvent.SeasonAdded(season.id))))
    }

object AddSeasonMessage:
  given Encoder[AddSeasonMessage] = deriveEncoder
  given Decoder[AddSeasonMessage] = deriveDecoder
