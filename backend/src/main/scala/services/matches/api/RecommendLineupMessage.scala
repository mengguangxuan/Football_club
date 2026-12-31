package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.objects.{LineupAssignment, MatchId, MatchState}
import services.matches.objects.apiTypes.LineupRecommendation
import services.matches.utils.LineupRecommendations
import services.squad.api.GetSquadDepthMessage
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.tactics.api.GetTacticMessage
import services.tactics.objects.TacticId
import services.timeline.objects.ReadAt

final case class RecommendLineupMessage(
  at: ReadAt, matchId: MatchId, teamId: TeamId, tacticId: TacticId, tacticVersion: Int,
  locked: Vector[LineupAssignment], coverVacancies: Option[Boolean] = None
) extends APIMessage[Either[CareerError, LineupRecommendation]]:
  def plan(connection: Connection): IO[Either[CareerError, LineupRecommendation]] =
    (for
      game <- EitherT(GetMatchMessage(at, matchId).plan(connection))
      _ <- EitherT.cond[IO](game.home == teamId || game.away == teamId, (),
        CareerError.InvalidInput("Team does not play in this match"))
      _ <- EitherT.cond[IO](game.state == MatchState.Scheduled, (),
        CareerError.InvalidState("Lineup recommendations require an unregistered fixture"))
      tactic <- EitherT(GetTacticMessage(at, teamId, tacticId, tacticVersion).plan(connection))
      depth <- EitherT(GetSquadDepthMessage(at, teamId, tactic.formation, Some(locked)).plan(connection))
    yield LineupRecommendations.select(depth, coverVacancies.contains(true))).value

object RecommendLineupMessage:
  given Encoder[RecommendLineupMessage] = deriveEncoder
  given Decoder[RecommendLineupMessage] = deriveDecoder
