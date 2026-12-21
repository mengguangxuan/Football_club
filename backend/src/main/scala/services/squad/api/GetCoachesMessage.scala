package services.squad.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.Coach
import services.squad.tables.CoachVersionTable.CoachVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetCoachesMessage(at: ReadAt) extends APIMessage[Either[CareerError, Vector[Coach]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[Coach]]] =
    CoachVersionTable.list(c, at).map(Right(_))

object GetCoachesMessage:
  given Encoder[GetCoachesMessage] = deriveEncoder
  given Decoder[GetCoachesMessage] = deriveDecoder
