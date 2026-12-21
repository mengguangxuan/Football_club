package services.competition.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.objects.{SeasonId, Standing}
import services.matches.api.GetSeasonResultsMessage
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetStandingsMessage(at: ReadAt, seasonId: SeasonId) extends APIMessage[Either[CareerError, Vector[Standing]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Standing]]] =
    (for
      season <- EitherT(GetSeasonMessage(at, seasonId).plan(connection))
      results <- EitherT.liftF(GetSeasonResultsMessage(at, seasonId).plan(connection))
      rows <- EitherT.liftF(CalculateStandingsMessage(season, results).plan(connection))
    yield rows).value

object GetStandingsMessage:
  given Encoder[GetStandingsMessage] = deriveEncoder
  given Decoder[GetStandingsMessage] = deriveDecoder
