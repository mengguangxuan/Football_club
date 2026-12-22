package services.matches.api

import cats.effect.IO
import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.Player
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetMatchPlayersMessage(at: ReadAt, matchId: MatchId, teamId: TeamId)
    extends APIMessage[Either[CareerError, Vector[Player]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Player]]] =
    MatchVersionTable.teamPlayers(connection, at, matchId, teamId)

object GetMatchPlayersMessage:
  given Decoder[GetMatchPlayersMessage] = deriveDecoder
