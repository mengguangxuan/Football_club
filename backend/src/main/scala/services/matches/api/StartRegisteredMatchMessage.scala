package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.objects.{DetailedMatch, ManagerProgress, MatchClock, MatchId, MatchPlan, MatchResult, MatchSelection, MatchState}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.{FixtureRules, LineupRules}
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, ReadAt, TimelineCommand}

/** Internal command. The caller supplies both selections, including the computer manager's lineup. */
final case class StartRegisteredMatchMessage(write: WorldWrite, actor: String, matchId: MatchId,
    home: MatchSelection, away: MatchSelection) extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj("match" -> matchId.asJson, "home" -> home.asJson, "away" -> away.asJson)
    (for
      _ <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      operation <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.StartMatch, request).plan(connection))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => start(connection, op)
    yield receipt).value

  private val clock = MatchClock(0, 0)

  private def select(c: Connection, at: ReadAt, team: TeamId, selection: MatchSelection): EitherT[IO, CareerError, MatchPlan] =
    for
      squad <- EitherT(GetRegisteredSquadMessage(at, team, at.instant).plan(c))
      tactic <- EitherT(GetTacticMessage(at, team, selection.tacticId, selection.tacticVersion).plan(c))
      plan <- EitherT.fromEither[IO](LineupRules.validatePlan(Vector(tactic), team, clock, selection, squad, manager = true))
      _ <- EitherT.fromEither[IO](LineupRules.managerFormation(plan))
    yield plan

  private def start(c: Connection, op: Operation.Pending): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
    for
      fixture <- EitherT(GetRegisteredMatchMessage(at, matchId).plan(c))
      playing <- EitherT.liftF(MatchVersionTable.hasPlaying(c, at))
      _ <- EitherT.fromEither[IO](FixtureRules.checkKickoff(at.instant, fixture, playing))
      left <- select(c, at, fixture.home, home)
      right <- select(c, at, fixture.away, away)
      plans = Vector(left, right)
      _ <- EitherT.cond[IO](plans.exists(_.coach.exists(_.control == CoachControl.Player)), (),
        CareerError.InvalidState("The player does not manage either team"))
      ids = plans.flatMap(p => LineupRules.players(p.lineup))
      _ <- EitherT.cond[IO](ids.distinct.size == ids.size, (), CareerError.InvalidInput("Duplicate registration"))
      participants <- EitherT(GetAthletesMessage(at, ids.toSet).plan(c))
      detail = DetailedMatch(clock, MatchResult(0, 0), plans, participants, Set.empty, 0, 0,
        Vector.empty, Vector.empty, manager = Some(ManagerProgress.initial))
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      _ <- EitherT.liftF(MatchVersionTable.append(c, step, Vector(fixture.copy(state = MatchState.Playing(detail)))))
      _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.MatchStarted(matchId))).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
