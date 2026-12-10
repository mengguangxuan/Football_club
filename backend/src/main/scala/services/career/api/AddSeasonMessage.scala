package services.career.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CareerState, CompetitionSeason}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.utils.WorldRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class AddSeasonMessage(
  write: WorldWrite,
  season: CompetitionSeason
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    def update(change: CareerState => Either[CareerError, CareerState], event: CareerEvent): IO[Either[CareerError, WorldUpdate]] =
      WorldFrameTable.write(connection, write, request)(state => change(state).map(next => Vector(next -> event)))
    update(state => WorldRules.addSeason(state, season), CareerEvent.SeasonAdded(season.id))

object AddSeasonMessage:
  given Encoder[AddSeasonMessage] = deriveEncoder
  given Decoder[AddSeasonMessage] = deriveDecoder
