package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.api.{ApplyMatchFatigueMessage, GetAthletesMessage}
import services.athlete.objects.{Athlete, AthleteId}
import services.career.objects.{CareerError, CareerEvent}
import services.dressingroom.api.ReviewMatchParticipationMessage
import services.matches.objects.*
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.FixtureRules
import services.squad.api.{GetRegisteredCoachMessage, GetRegisteredSquadMessage}
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.timeline.api.TimelineWrite
import services.timeline.objects.{ReadAt, WriteStep}

trait MatchWrite extends TimelineWrite:
  import MatchWrite.*
  def matchId: MatchId
  private[matches] def play(ctx: Context): Check[Change]

  final protected def execute(c: Connection, step: WriteStep, seed: Long): Check[Vector[CareerEvent]] =
    val at = step.base
    for
      fixture <- EitherT(GetMatchMessage(at, matchId).plan(c))
      change <- play(Context(c, at, seed, fixture))
      _ <- EitherT.liftF(MatchVersionTable.append(c, at.worldId, step.at.revision, Vector(change.fixture)))
      _ <- EitherT.liftF(change.save(step.at.revision))
      reactions <- change.fixture.state match
        case MatchState.Finished(_, Some(_)) =>
          for
            _ <- EitherT(ApplyMatchFatigueMessage(step, matchId).plan(c))
            events <- EitherT(ReviewMatchParticipationMessage(step, change.fixture).plan(c))
          yield events
        case _ => EitherT.rightT[IO, CareerError](Vector.empty[CareerEvent])
    yield change.event +: reactions

private[matches] object MatchWrite:
  type Check[A] = EitherT[IO, CareerError, A]
  final case class Change(fixture: Match, event: CareerEvent, save: Long => IO[Unit] = _ => IO.unit)

  final case class Context(c: Connection, at: ReadAt, seed: Long, fixture: Match):
    def kickoff: Check[Unit] =
      EitherT(MatchVersionTable.hasPlaying(c, at).map(FixtureRules.checkKickoff(at.instant, fixture, _)))

    def squad(team: TeamId): Check[SquadAt] =
      EitherT(GetRegisteredSquadMessage(at, team, at.instant).plan(c))

    def matchSquad(team: TeamId, detail: DetailedMatch): Check[SquadAt] =
      val registered = detail.players.iterator.filter(_.teamId == team).map(_.athleteId).toSet
      EitherT(GetRegisteredCoachMessage(at, team, at.instant).plan(c)).map(SquadAt(_, registered, registered))

    def athletes(ids: Set[AthleteId]): Check[Vector[Athlete]] = EitherT(GetAthletesMessage(at, ids).plan(c))

    def tactic(team: TeamId, selection: MatchSelection): Check[Tactic] =
      EitherT(GetTacticMessage(at, team, selection.tacticId, selection.tacticVersion).plan(c))
