package services.competition.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.competition.objects.CompetitionSeason
import services.competition.tables.SeasonTable.SeasonTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetSeasonsMessage(at: ReadAt) extends APIMessage[Either[CareerError, Vector[CompetitionSeason]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[CompetitionSeason]]] =
    SeasonTable.list(c, at).map(Right(_))

object GetSeasonsMessage:
  given Encoder[GetSeasonsMessage] = deriveEncoder
  given Decoder[GetSeasonsMessage] = deriveDecoder
