package services.career.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId, SeasonId, Standing}
import services.career.utils.WorldRules
import services.system.api.APIMessage

final case class GetStandingsMessage(worldId: CareerId, seasonId: SeasonId, revision: Option[Long]) extends APIMessage[Either[CareerError, Vector[Standing]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[Standing]]] =
    GetWorldMessage(worldId, revision).plan(connection).map(_.flatMap { frame =>
      frame.state.seasons.find(_.id == seasonId).toRight(CareerError.Missing("Season not found"))
        .map(WorldRules.standings(frame.state, _))
    })

object GetStandingsMessage:
  given Encoder[GetStandingsMessage] = deriveEncoder
  given Decoder[GetStandingsMessage] = deriveDecoder
