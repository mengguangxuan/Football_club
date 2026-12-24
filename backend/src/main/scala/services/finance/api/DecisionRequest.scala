package services.finance.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.Json
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.finance.objects.ClubDecision
import services.finance.objects.apiTypes.ClubFinances
import services.finance.tables.ClubDecisionTable.ClubDecisionTable
import services.finance.utils.{BoardPolicy, DecisionOptions}
import services.matches.api.HasPlayingMatchMessage
import services.squad.api.{GetRegisteredCoachMessage, GetTeamsMessage}
import services.squad.objects.{CoachControl, Team, TeamId}
import services.system.api.DeferredRoute
import services.timeline.api.{BeginOperationMessage, TimelineWrite}
import services.timeline.objects.{Operation, ReadAt, TimelineCommand, WriteStep}

private[finance] trait DecisionRequest extends DeferredRoute.Request:
  def write: WorldWrite
  def actor: String
  def teamId: TeamId
  def reason: String
  def key: Json
  def kind: TimelineCommand
  private[finance] def prepare(c: Connection, at: ReadAt, teams: Vector[Team], state: ClubFinances, choose: DecisionOptions.Chooser):
    EitherT[IO, CareerError, IO[ClubDecision]]

  final def plan(c: Connection): IO[Either[CareerError, IO[TimelineWrite]]] =
    planWith(c, DecisionOptions.choose)

  private[finance] def planWith(c: Connection, choose: DecisionOptions.Chooser): IO[Either[CareerError, IO[TimelineWrite]]] =
    (for
      op <- EitherT(BeginOperationMessage(write, actor, kind, key).plan(c))
      job <- op match
        case Operation.Replay(_) =>
          EitherT.rightT[IO, CareerError](IO.pure[TimelineWrite](RecordDecision(this, None)))
        case pending: Operation.Pending =>
          val at = pending.base
          for
            _ <- EitherT.cond[IO](reason.length <= 500, (), CareerError.InvalidInput("说明不能超过 500 字"))
            coach <- EitherT(GetRegisteredCoachMessage(at, teamId, at.instant).plan(c))
            _ <- EitherT.cond[IO](coach.exists(_.control == CoachControl.Player), (),
              CareerError.InvalidState("只能代表执教球队谈判"))
            playing <- EitherT.liftF(HasPlayingMatchMessage(at).plan(c))
            _ <- EitherT.cond[IO](!playing, (), CareerError.InvalidState("请先完成比赛"))
            teams <- EitherT(GetTeamsMessage(at).plan(c))
            finances <- EitherT(GetClubFinancesMessage(at).plan(c))
            task <- prepare(c, at, teams, finances, choose)
          yield task.map[TimelineWrite](d => RecordDecision(this, Some(d)))
    yield job).value

/** Never decoded from HTTP. TimelineWrite rechecks ownership, revision and operation identity. */
private final case class RecordDecision(request: DecisionRequest, result: Option[ClubDecision]) extends TimelineWrite:
  def write = request.write
  def actor = request.actor
  protected def command = request.kind
  protected def operationKey = request.key

  protected def execute(c: Connection, step: WriteStep, seed: Long) =
    for
      decision <- EitherT.fromOption[IO](result, CareerError.Conflict("请重新确认操作"))
      _ <- EitherT.liftF[IO, CareerError, Unit](ClubDecisionTable.append(c, step.at,
        BoardPolicy.season(step.at.instant), decision))
      event = decision match
        case b: ClubDecision.Budget => CareerEvent.BudgetDecided(b.teamId)
        case t: ClubDecision.Transfer => CareerEvent.TransferDiscussed(t.buyer, t.athleteId)
    yield Vector(event)
