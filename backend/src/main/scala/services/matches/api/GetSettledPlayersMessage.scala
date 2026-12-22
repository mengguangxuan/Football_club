package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.PlayingTime
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** Only a detailed match finished in this exact revision can cause fatigue. */
final case class GetSettledPlayersMessage(at: ReadAt, matchId: MatchId)
    extends APIMessage[Either[CareerError, Vector[PlayingTime]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[PlayingTime]]] =
    MatchVersionTable.settledAt(connection, at, matchId).map { played =>
      Either.cond(played.nonEmpty, played, CareerError.InvalidState("No confirmed appearances in this revision"))
    }
