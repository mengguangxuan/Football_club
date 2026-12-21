package services.squad.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.Team
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetTeamsMessage(at: ReadAt) extends APIMessage[Either[CareerError, Vector[Team]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[Team]]] =
    TeamVersionTable.list(c, at).map(Right(_))

object GetTeamsMessage:
  given Encoder[GetTeamsMessage] = deriveEncoder
  given Decoder[GetTeamsMessage] = deriveDecoder
