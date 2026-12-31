package services.matches.api

import services.tactics.api.GetTacticMessage
import services.tactics.objects.Tactic
import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.api.{ApplyMatchFatigueMessage, GetAthletesMessage}
import services.athlete.objects.{Athlete, AthleteId}
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.api.ReviewMatchParticipationMessage
import services.matches.api.MatchWrite.{Check, Context}
import services.matches.objects.*
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.FixtureRules
import services.squad.api.{GetRegisteredCoachMessage, GetRegisteredSquadMessage}
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.timeline.api.TimelineWrite
import services.timeline.objects.{ReadAt, WriteStep}

trait MatchWrite extends TimelineWrite:
  def matchId: MatchId
  private[matches] def play(ctx: Context): Check[Match]

  final protected def execute(c: Connection, step: WriteStep, seed: Long): Check[Vector[CareerEvent]] =
    val at = step.base
    for
      fixture <- EitherT(GetMatchMessage(at, matchId).plan(c))
      updated <- play(Context(c, step, seed, fixture))
      event = updated.state match
        case MatchState.Finished(_, _) => CareerEvent.MatchFinished(matchId)
        case MatchState.Playing(_) if fixture.state == MatchState.Scheduled => CareerEvent.MatchStarted(matchId)
        case MatchState.Playing(_) => CareerEvent.MatchChanged(matchId)
        case MatchState.Scheduled => throw new IllegalStateException("Match command left the fixture scheduled")
      _ <- EitherT.liftF(MatchVersionTable.append(c, at.worldId, step.at.revision, Vector(updated)))
      reactions <- updated.state match
        case MatchState.Finished(_, Some(detail)) =>
          for
            _ <- EitherT(ApplyMatchFatigueMessage(step, matchId).plan(c))
            events <- EitherT(ReviewMatchParticipationMessage(step, matchId, detail.openingPlans.flatMap(_.coach)).plan(c))
          yield events
        case _ => EitherT.rightT[IO, CareerError](Vector.empty[CareerEvent])
    yield event +: reactions

private[matches] object MatchWrite:
  type Check[A] = EitherT[IO, CareerError, A]

  private[matches] def matchSquad(c: Connection, at: ReadAt, team: TeamId, detail: DetailedMatch): MatchWrite.Check[SquadAt] =
    val opening = detail.openingPlans.find(_.teamId == team)
    val registered = opening.toVector.flatMap(_.lineup.athleteIds).toSet
    val shirts = opening.flatMap(_.shirtNumbers).getOrElse(Vector.empty)
    EitherT(GetRegisteredCoachMessage(at, team, at.instant).plan(c)).map(SquadAt(_, registered, registered, shirts))

  final case class Context(c: Connection, step: WriteStep, seed: Long, fixture: Match):
    private val at = step.base
    def kickoff: Check[Unit] =
      EitherT(MatchVersionTable.hasPlaying(c, at).map(FixtureRules.checkKickoff(at.instant, fixture, _)))

    def squad(team: TeamId): Check[SquadAt] =
      EitherT(GetRegisteredSquadMessage(at, team, at.instant).plan(c))

    def matchSquad(team: TeamId, detail: DetailedMatch): Check[SquadAt] =
      MatchWrite.matchSquad(c, at, team, detail)

    def athletes(ids: Set[AthleteId]): Check[Vector[Athlete]] = EitherT(GetAthletesMessage(at, ids).plan(c))

    def tactic(team: TeamId, selection: MatchSelection): Check[Tactic] =
      EitherT(GetTacticMessage(at, team, selection.tacticId, selection.tacticVersion).plan(c))
