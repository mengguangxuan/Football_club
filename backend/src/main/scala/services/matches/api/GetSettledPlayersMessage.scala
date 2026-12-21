package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.{ManagerPhase, MatchId, MatchState, Player}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** Only a detailed match finished in this exact revision can cause fatigue. */
final case class GetSettledPlayersMessage(at: ReadAt, matchId: MatchId)
    extends APIMessage[Either[CareerError, Vector[Player]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Player]]] =
    MatchVersionTable.settledAt(connection, at, matchId).map { fixture =>
      val played = for
        game <- fixture
        detail <- game.state match
          case MatchState.Finished(score, Some(detail)) if detail.score == score => Some(detail)
          case _ => None
        progress <- detail.manager.filter(_.phase == ManagerPhase.FullTime)
      yield progress.players.filter(_.enteredMs.isDefined)
      played.filter(_.nonEmpty).toRight(CareerError.InvalidState("No confirmed appearances in this revision"))
    }
