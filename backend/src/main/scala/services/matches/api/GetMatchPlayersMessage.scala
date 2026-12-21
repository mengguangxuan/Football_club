package services.matches.api

import cats.effect.IO
import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.{MatchId, MatchState, Player}
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetMatchPlayersMessage(at: ReadAt, matchId: MatchId, teamId: TeamId)
    extends APIMessage[Either[CareerError, Vector[Player]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Player]]] =
    GetMatchMessage(at, matchId).plan(connection).map(_.flatMap { game =>
      if game.home != teamId && game.away != teamId then Left(CareerError.InvalidInput("Team is not playing"))
      else game.state match
        case MatchState.Playing(detail) => Right(detail.players.filter(_.teamId == teamId))
        case MatchState.Finished(_, Some(detail)) => Right(detail.players.filter(_.teamId == teamId))
        case _ => Left(CareerError.InvalidState("No detailed lineup"))
    })

object GetMatchPlayersMessage:
  given Decoder[GetMatchPlayersMessage] = deriveDecoder
