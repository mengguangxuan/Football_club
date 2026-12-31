package services.tactics.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.tactics.objects.TacticId
import services.tactics.objects.apiTypes.TacticHistoryPage
import services.tactics.tables.TacticTable.TacticTable
import services.timeline.objects.ReadAt

final case class GetTacticHistoryMessage(
  at: ReadAt, teamId: TeamId, tacticId: TacticId, limit: Int, beforeVersion: Option[Int] = None
) extends APIMessage[Either[CareerError, TacticHistoryPage]]:
  def plan(connection: Connection): IO[Either[CareerError, TacticHistoryPage]] =
    if limit < 1 || limit > 100 || beforeVersion.exists(_ < 1) then
      IO.pure(Left(CareerError.InvalidInput("Invalid tactic history page")))
    else
      TacticTable.history(connection, at, teamId, tacticId, beforeVersion, limit + 1).map { rows =>
        if rows.isEmpty && beforeVersion.isEmpty then Left(CareerError.Missing("Unknown tactic for this team"))
        else
          val entries = rows.take(limit)
          val next = Option.when(rows.size > limit)(entries.last.version)
          Right(TacticHistoryPage(at, entries, next))
      }

object GetTacticHistoryMessage:
  given Encoder[GetTacticHistoryMessage] = deriveEncoder
  given Decoder[GetTacticHistoryMessage] = deriveDecoder
