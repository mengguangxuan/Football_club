package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.{MatchId, MatchState}
import services.matches.objects.apiTypes.MatchReport
import services.matches.tables.MatchReportTable.MatchReportTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetRegisteredMatchReportMessage(at: ReadAt, matchId: MatchId)
    extends APIMessage[Either[CareerError, MatchReport]]:
  def plan(connection: Connection): IO[Either[CareerError, MatchReport]] =
    GetRegisteredMatchMessage(at, matchId).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(game) => game.state match
        case MatchState.Finished(_, Some(_)) =>
          MatchReportTable.read(connection, at.worldId, matchId, at.revision).map(
            _.toRight(CareerError.InvalidState("Missing official report")))
        case MatchState.Finished(_, None) => IO.pure(Left(CareerError.InvalidState("Summary has no report")))
        case _ => IO.pure(Left(CareerError.InvalidState("Match is not finished")))
    }
