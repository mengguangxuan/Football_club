package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.matches.objects.{DetailedMatch, MatchId, Player}
import services.matches.utils.MatchParticipation
import services.squad.objects.TeamId
import services.system.api.APIMessage

/** Internal query over an already loaded match, including historical revisions. */
final case class GetMatchPlayersMessage(matchId: MatchId, detail: DetailedMatch, teamId: TeamId)
  extends APIMessage[Vector[Player]]:
  override def plan(connection: Connection): IO[Vector[Player]] =
    IO.delay(MatchParticipation.players(matchId, detail, teamId))
