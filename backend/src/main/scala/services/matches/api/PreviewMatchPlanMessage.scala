package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.objects.CareerError
import services.matches.objects.*
import services.matches.objects.apiTypes.{MatchPlanPreview, TargetAssignment}
import services.matches.utils.{LineupRules, PlanAssignments}
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.tactics.api.GetTacticMessage
import services.timeline.objects.ReadAt

final case class PreviewMatchPlanMessage(
    at: ReadAt, matchId: MatchId, teamId: TeamId, selection: MatchSelection)
    extends APIMessage[Either[CareerError, MatchPlanPreview]]:
  def plan(c: Connection): IO[Either[CareerError, MatchPlanPreview]] =
    val lineup = selection.lineup
    val denied = CareerError.InvalidState("The player does not manage this team")
    (for
      fixture <- EitherT(GetMatchMessage(at, matchId).plan(c))
      _ <- EitherT.cond[IO](fixture.home == teamId || fixture.away == teamId, (),
        CareerError.InvalidInput("Team does not play in this match"))
      tactic <- EitherT(GetTacticMessage(at, teamId, selection.tacticId, selection.tacticVersion).plan(c))
      assignments <- fixture.state match
        case MatchState.Finished(_, _) => EitherT.leftT[IO, Vector[TargetAssignment]](
          CareerError.InvalidState("Match has ended"): CareerError)
        case MatchState.Scheduled =>
          for
            squad <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
            _ <- EitherT.cond[IO](squad.coach.exists(_.control == CoachControl.Player), (), denied)
            _ <- EitherT.fromEither[IO](LineupRules.validatePlan(tactic, teamId, lineup, squad))
            athletes <- EitherT(GetAthletesMessage(at, lineup.athleteIds.toSet).plan(c))
          yield PlanAssignments.resolve(tactic, lineup, athletes, Vector.empty)
        case MatchState.Playing(detail) =>
          for
            previous <- EitherT.fromOption[IO](detail.currentPlan(teamId), CareerError.InvalidState("Missing active plan"))
            roster <- MatchWrite.matchSquad(c, at, teamId, detail)
            _ <- EitherT.cond[IO](roster.coach == previous.coach && roster.coach.exists(_.control == CoachControl.Player), (), denied)
            // Pure simulation of the same validation as ChangeMatchPlan. The returned fixture is discarded.
            _ <- EitherT.fromEither[IO](LineupRules.change(fixture, detail, previous, tactic, lineup, roster))
            frozen = detail.participants.filter(p => roster.members(p.id))
          yield PlanAssignments.resolve(tactic, lineup, frozen, detail.playerStates)
    yield MatchPlanPreview(at, matchId, teamId, selection, assignments)).value

object PreviewMatchPlanMessage:
  given Encoder[PreviewMatchPlanMessage] = deriveEncoder
  given Decoder[PreviewMatchPlanMessage] = deriveDecoder
