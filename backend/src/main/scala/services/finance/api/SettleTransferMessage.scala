package services.finance.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.finance.objects.TransferPayment
import services.finance.tables.TransferLedgerTable.TransferLedgerTable
import services.finance.utils.{BoardPolicy, DecisionRules}
import services.finance.objects.NegotiationStatus
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class SettleTransferMessage(step: WriteStep, athleteId: AthleteId, seller: TeamId, buyer: TeamId, incoming: Boolean)
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(c: Connection): IO[Either[CareerError, Unit]] =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      state <- EitherT(GetClubFinancesMessage(step.base).plan(c))
      fee <- if incoming then EitherT.fromOption[IO](
        DecisionRules.history(state, buyer, seller, athleteId).headOption
          .filter(_.status == NegotiationStatus.Accepted).map(_.priceEur),
        CareerError.InvalidState("请先与卖方就转会费达成协议"))
        else EitherT.liftF[IO, CareerError, Long](BoardPolicy.load.map(_.fee(athleteId)))
      _ <- EitherT.cond[IO](state.budgets.exists(b => b.teamId == buyer && b.availableEur >= fee),
        (), CareerError.InvalidState("买方转会预算不足，无法完成交易。"))
      payment = TransferPayment(step.at.revision, step.at.instant, athleteId, seller, buyer,
        fee, fee * state.salePercent / 100)
      _ <- EitherT.liftF(TransferLedgerTable.append(c, step.at, state.seasonStartYear, payment))
    yield ()).value
