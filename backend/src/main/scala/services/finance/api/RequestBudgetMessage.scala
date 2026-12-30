package services.finance.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.competition.api.{GetSeasonsMessage, GetStandingsMessage}
import services.competition.objects.Standing
import services.finance.objects.ClubDecision
import services.finance.objects.apiTypes.ClubFinances
import services.finance.utils.{Choice, DecisionOptions, DecisionRules}
import services.squad.objects.{Team, TeamId}
import services.timeline.objects.{ReadAt, TimelineCommand}

final case class RequestBudgetMessage(write: WorldWrite, actor: String, teamId: TeamId,
    amountEur: Long, reason: String) extends DecisionRequest:
  def kind = TimelineCommand.RequestBudget
  def key = Json.obj("teamId" -> teamId.asJson, "amountEur" -> amountEur.asJson, "reason" -> reason.asJson)

  private[finance] def prepare(c: Connection, at: ReadAt, teams: Vector[Team], state: ClubFinances, choose: DecisionOptions.Chooser) =
    for
      _ <- EitherT.cond[IO](DecisionRules.grant(state.decisions, teamId).isEmpty, (),
        CareerError.InvalidState("本预算年度已申请过追加资金"))
      _ <- EitherT.cond[IO](amountEur >= 10000 && amountEur <= 100000000 && reason.trim.nonEmpty,
        (), CareerError.InvalidInput("请填写申请理由，金额范围为 1 万至 1 亿欧元"))
      budget <- EitherT.fromOption[IO](state.budgets.find(_.teamId == teamId), CareerError.Missing("未找到预算"))
      seasons <- EitherT(GetSeasonsMessage(at).plan(c))
      table <- seasons.find(s => s.teams(teamId) && !s.startsAt.isAfter(at.instant) && at.instant.isBefore(s.endsAt)) match
        case None => EitherT.rightT[IO, CareerError](Vector.empty[Standing])
        case Some(s) => EitherT(GetStandingsMessage(at, s.id).plan(c))
      rank = table.indexWhere(_.teamId == teamId) + 1
      cap = (budget.annualEur / 5).min(30000000L)
      limit = amountEur.min(cap)
      facts = Json.obj("club" -> teams.find(_.id == teamId).asJson, "rank" -> Option.when(rank > 0)(rank).asJson,
        "clubs" -> table.size.asJson, "budget" -> budget.asJson, "requestedEur" -> amountEur.asJson)
      immediate = Choice("approve", limit, "同意追加这笔资金，请优先补强最薄弱的位置。")
      partial = Choice("partial", limit / 2, "我们愿意分担一部分费用，请在现有额度内调整引援计划。")
      condition = Choice("conditional", limit, "先出售球员，累计成交额达到承诺金额后再拨款。")
      reject = Choice("decline", 0L, "目前的资金安排应优先保障球队运营，本次不再追加。")
      options = if amountEur > cap * 2 then Vector(reject, condition)
        else if amountEur > cap then Vector(partial, condition, reject)
        else if rank > 0 && rank > table.size - 3 || amountEur <= cap / 2 then Vector(immediate, partial, condition, reject)
        else Vector(condition, partial, immediate, reject)
      decision <- EitherT.liftF(choose("董事会", reason, facts, options))
    yield decision.map[ClubDecision] { (choice, reply, ai) =>
      ClubDecision.Budget(at.revision + 1, teamId, amountEur, choice.amount,
        choice.code == "conditional", reason, reply, ai)
    }

object RequestBudgetMessage:
  given Decoder[RequestBudgetMessage] = deriveDecoder
  given Encoder[RequestBudgetMessage] = deriveEncoder
