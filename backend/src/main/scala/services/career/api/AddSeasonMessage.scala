package services.career.api

import services.competition.objects.CompetitionSeason
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.competition.api.ValidateSeasonMessage
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class AddSeasonMessage(
  write: WorldWrite,
  season: CompetitionSeason
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      ValidateSeasonMessage(season).plan(connection).map(_.flatMap { _ =>
        Either.cond(season.teams.subsetOf(state.teams.map(_.id).toSet) && !state.seasons.exists(_.id == season.id),
          Vector(CareerChange(state.copy(seasons = state.seasons :+ season), Vector(CareerEvent.SeasonAdded(season.id)))),
          CareerError.InvalidInput("Unknown season team or duplicate season ID"))
      })
    }

object AddSeasonMessage:
  given Encoder[AddSeasonMessage] = deriveEncoder
  given Decoder[AddSeasonMessage] = deriveDecoder
