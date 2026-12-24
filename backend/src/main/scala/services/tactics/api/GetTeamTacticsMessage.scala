package services.tactics.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.tactics.objects.Tactic
import services.tactics.tables.TacticTable.TacticTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetTeamTacticsMessage(at: ReadAt, teamId: TeamId) extends APIMessage[Either[services.career.objects.CareerError, Vector[Tactic]]]:
  def plan(connection: Connection): IO[Either[services.career.objects.CareerError, Vector[Tactic]]] =
    TacticTable.latest(connection, at, teamId).map(Right(_))

object GetTeamTacticsMessage:
  given Encoder[GetTeamTacticsMessage] = deriveEncoder
  given Decoder[GetTeamTacticsMessage] = deriveDecoder
