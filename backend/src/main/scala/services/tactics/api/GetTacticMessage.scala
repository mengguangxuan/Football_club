package services.tactics.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.tactics.objects.{Tactic, TacticId}
import services.tactics.tables.TacticTable.TacticTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetTacticMessage(at: ReadAt, teamId: TeamId, tacticId: TacticId, version: Int)
    extends APIMessage[Either[CareerError, Tactic]]:
  def plan(connection: Connection): IO[Either[CareerError, Tactic]] =
    TacticTable.read(connection, at, tacticId, Some(version)).map(
      _.collect { case (owner, tactic) if owner == teamId => tactic }
        .toRight(CareerError.Missing("Unknown tactic version for this team")))

object GetTacticMessage:
  given Encoder[GetTacticMessage] = deriveEncoder
  given Decoder[GetTacticMessage] = deriveDecoder
