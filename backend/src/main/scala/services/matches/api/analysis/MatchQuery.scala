package services.matches.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.*
import services.matches.tables.MatchPlaybackTable.MatchPlaybackTable
import services.matches.utils.RecordedMatch
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.objects.apiTypes.MatchReport
import services.system.api.APIMessage

/** Only the outermost query reads the database. Nested plans share this request's recording. */
trait MatchQuery[A] extends APIMessage[Either[CareerError, A]]:
  def worldId: CareerId
  def matchId: MatchId
  protected def summaryOnly: A
  private[matches] def plan(connection: Connection, recording: RecordedMatch): IO[A]

  protected def fromReport(report: MatchReport): Option[A] = None

  final override def plan(connection: Connection): IO[Either[CareerError, A]] =
    MatchReportTable.read(connection, worldId, matchId).flatMap {
      case Some(report) => IO.pure(fromReport(report).toRight(CareerError.InvalidState("Metric not collected by GRF")))
      case None => legacy(connection)
    }

  private def legacy(connection: Connection): IO[Either[CareerError, A]] =
    GetMatchMessage(worldId, matchId, None).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(fixture) => fixture.state match
        case MatchState.Finished(_, Some(detail)) if detail.manager.isDefined =>
          IO.pure(Left(CareerError.InvalidState("Missing confirmed GRF report")))
        case MatchState.Finished(_, Some(detail)) =>
          MatchPlaybackTable.read(connection, worldId, matchId, 0, detail.clock.minute).flatMap { playback =>
            MatchQuery.recording(connection, fixture, detail, playback)
              .flatMap(play => plan(connection, play)).map(Right(_))
          }
        case MatchState.Finished(_, None) => IO.pure(Right(summaryOnly))
        case _ => IO.pure(Left(CareerError.InvalidState("比赛结束后才能查看赛后分析。")))
    }

object MatchQuery:
  private[matches] def recording(connection: Connection, fixture: Match, detail: DetailedMatch,
      playback: Vector[MatchFrame]): IO[RecordedMatch] =
    val appearances = Vector(fixture.home, fixture.away).traverse { team =>
      GetMatchPlayersMessage(fixture.id, detail, team).plan(connection)
    }.map(_.flatten.filter(_.playedSeconds > 0))
    appearances.memoize.map(new RecordedMatch(fixture, detail, playback, _))
