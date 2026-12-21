package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.matches.objects.{MatchId, MatchState, Player}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.squad.objects.{CoachAppointment, TeamId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** A summary or a different appointment breaks the sequence of verifiable appearances. */
final case class GetRecentMatchPlayersMessage(at: ReadAt, team: TeamId, coach: Option[CoachAppointment])
    extends APIMessage[Vector[(MatchId, Vector[Player])]]:
  def plan(connection: Connection): IO[Vector[(MatchId, Vector[Player])]] =
    MatchVersionTable.recent(connection, at, team, if coach.isEmpty then 1 else -1).map { matches =>
      matches.iterator.map { game =>
        game.state match
          case MatchState.Finished(_, Some(detail)) if coach.forall(c =>
              detail.plans.exists(p => p.teamId == team && p.coach.contains(c))) =>
            Some(game.id -> detail.players.filter(_.teamId == team))
          case _ => None
      }.takeWhile(_.isDefined).flatten.toVector
    }
