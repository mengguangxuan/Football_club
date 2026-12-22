package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.PlayingTime
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.squad.objects.{CoachAppointment, TeamId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** A summary or a different appointment breaks the sequence of verifiable appearances. */
final case class GetRecentMatchPlayersMessage(at: ReadAt, team: TeamId, coach: Option[CoachAppointment])
    extends APIMessage[Vector[(MatchId, Vector[PlayingTime])]]:
  def plan(connection: Connection): IO[Vector[(MatchId, Vector[PlayingTime])]] =
    MatchVersionTable.recentPlayers(connection, at, team, coach)
