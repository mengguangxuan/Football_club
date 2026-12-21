package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.{Match, MatchId}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetRegisteredMatchMessage(at: ReadAt, matchId: MatchId) extends APIMessage[Either[CareerError, Match]]:
  def plan(connection: Connection): IO[Either[CareerError, Match]] =
    MatchVersionTable.getAt(connection, at, matchId).map(_.toRight(CareerError.Missing("Match not found"))).recover {
      case error: io.circe.DecodingFailure if error.message == services.matches.objects.DetailedMatch.incompatible =>
        Left(CareerError.InvalidState(error.message))
    }
