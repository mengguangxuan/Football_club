package services.matches.api

import cats.effect.IO
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchReport
import services.matches.tables.MatchReportTable.MatchReportTable
import services.system.api.APIMessage

final case class GetMatchReportMessage(worldId: CareerId, matchId: MatchId)
  extends APIMessage[Either[CareerError, MatchReport]]:
  override def plan(connection: Connection): IO[Either[CareerError, MatchReport]] =
    MatchReportTable.read(connection, worldId, matchId).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(Some(report)) => IO.pure(Right(report))
      case Right(None) => GetMatchMessage(worldId, matchId, None).plan(connection).map(_.flatMap { fixture =>
        fixture.state match
          case MatchState.Finished(_, _) => Left(CareerError.InvalidState("本场比赛没有正式 GRF 报告。"))
          case _ => Left(CareerError.InvalidState("比赛结束后才能查看赛后分析。"))
      })
    }

object GetMatchReportMessage:
  given Encoder[GetMatchReportMessage] = deriveEncoder
  given Decoder[GetMatchReportMessage] = deriveDecoder
