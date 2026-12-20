package services.matches.api

import cats.effect.IO
import cats.syntax.all.*
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchReport
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.utils.RecordedMatch
import services.system.api.APIMessage

final case class GetMatchReportMessage(worldId: CareerId, matchId: MatchId)
  extends APIMessage[Either[CareerError, MatchReport]]:
  override def plan(connection: Connection): IO[Either[CareerError, MatchReport]] =
    MatchReportTable.read(connection, worldId, matchId).flatMap {
      case Some(report) => IO.pure(Right(report))
      case None => legacy(connection)
    }

  private def legacy(connection: Connection): IO[Either[CareerError, MatchReport]] =
    GetMatchMessage(worldId, matchId, None).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(fixture) => fixture.state match
        case MatchState.Finished(_, Some(detail)) if detail.manager.isDefined =>
          IO.pure(Left(CareerError.InvalidState("Missing confirmed GRF report")))
        case MatchState.Finished(_, Some(detail)) =>
          MatchPlaybackTable.read(connection, worldId, matchId, 0, detail.clock.minute).flatMap { playback =>
            legacyReport(connection, fixture, detail, playback).map(Right(_))
          }
        case MatchState.Finished(_, None) => IO.pure(Right(MatchReport(Vector.empty, Vector.empty)))
        case _ => IO.pure(Left(CareerError.InvalidState("比赛结束后才能查看赛后分析。")))
    }

  private[matches] def legacyReport(connection: Connection, fixture: Match, detail: DetailedMatch,
      playback: Vector[MatchFrame]): IO[MatchReport] =
    Vector(fixture.home, fixture.away).traverse { team =>
      GetMatchPlayersMessage(fixture.id, detail, team).plan(connection)
    }.map { players =>
      new RecordedMatch(fixture, detail, playback).report(players.flatten.filter(_.playedSeconds > 0))
    }

object GetMatchReportMessage:
  given Encoder[GetMatchReportMessage] = deriveEncoder
  given Decoder[GetMatchReportMessage] = deriveDecoder
