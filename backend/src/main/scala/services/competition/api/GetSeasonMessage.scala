package services.competition.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.objects.{CompetitionSeason, SeasonId}
import services.competition.tables.SeasonTable.SeasonTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetSeasonMessage(at: ReadAt, id: SeasonId) extends APIMessage[Either[CareerError, CompetitionSeason]]:
  def plan(connection: Connection): IO[Either[CareerError, CompetitionSeason]] =
    SeasonTable.getAt(connection, at, id).map(_.toRight(CareerError.Missing("Season not found")))

object GetSeasonMessage:
  given Encoder[GetSeasonMessage] = deriveEncoder
  given Decoder[GetSeasonMessage] = deriveDecoder
