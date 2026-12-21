package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import java.sql.Connection
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.objects.{MatchId, MatchSelection}
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.matches.utils.{FixtureRules, LineupRules}
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.squad.objects.apiTypes.SquadAt
import services.system.api.APIMessage
import services.timeline.api.{AppendEventsMessage, BeginOperationMessage, FinishOperationMessage, ReserveRevisionMessage}
import services.timeline.objects.{Operation, TimelineCommand}

final case class ChangeRegisteredMatchPlanMessage(write: WorldWrite, actor: String, matchId: MatchId,
    teamId: TeamId, selection: MatchSelection) extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj("match" -> matchId.asJson, "team" -> teamId.asJson, "selection" -> selection.asJson)
    (for
      _ <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      operation <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.ChangeMatchPlan, request).plan(connection))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => change(connection, op)
    yield receipt).value

  private def change(c: Connection, op: Operation.Pending): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
    for
      fixture <- EitherT(GetMatchMessage(at, matchId).plan(c))
      detail <- EitherT.fromEither[IO](FixtureRules.current(fixture))
      plans = detail.plans.filter(_.teamId == teamId)
      previous <- EitherT.fromOption[IO](plans.lastOption,
        CareerError.InvalidInput("Team is not playing"))
      coach <- EitherT(GetRegisteredCoachMessage(at, teamId, at.instant).plan(c))
      _ <- EitherT.cond[IO](coach == previous.coach && coach.exists(_.control == CoachControl.Player), (),
        CareerError.InvalidState("The player does not manage this team"))
      tactic <- EitherT(GetTacticMessage(at, teamId, selection.tacticId, selection.tacticVersion).plan(c))
      registered = LineupRules.players(plans.head.lineup).toSet
      squad = SquadAt(coach, registered, registered)
      revised <- EitherT.fromEither[IO](LineupRules.change(fixture, detail, previous, Vector(tactic), selection, squad))
      step <- EitherT(ReserveRevisionMessage(op, at.instant).plan(c))
      _ <- EitherT.liftF(MatchVersionTable.append(c, step.at.worldId, step.at.revision, Vector(revised)))
      _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.MatchChanged(matchId))).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
