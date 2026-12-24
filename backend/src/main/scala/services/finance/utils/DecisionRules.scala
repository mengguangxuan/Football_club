package services.finance.utils

import services.athlete.objects.AthleteId
import services.finance.objects.{ClubDecision, TransferBudget, TransferPayment}
import services.finance.objects.apiTypes.ClubFinances
import services.squad.objects.TeamId

private[finance] object DecisionRules:
  def grant(decisions: Vector[ClubDecision], team: TeamId) = decisions.collectFirst {
    case d: ClubDecision.Budget if d.teamId == team => d
  }

  def applyGrant(b: TransferBudget, decisions: Vector[ClubDecision], payments: Vector[TransferPayment]) =
    val extra = grant(decisions, b.teamId).filter { d =>
      !d.conditional || payments.filter(p => p.seller == b.teamId && p.revision > d.revision)
        .map(_.feeEur).sum >= d.grantedEur
    }.fold(0L)(_.grantedEur)
    b.copy(availableEur = b.availableEur + extra, extraEur = extra)

  def history(state: ClubFinances, buyer: TeamId, seller: TeamId, id: AthleteId) =
    val lastMove = state.payments.find(_.athleteId == id).fold(-1L)(_.revision)
    state.decisions.collect {
      case t: ClubDecision.Transfer if t.buyer == buyer && t.seller == seller &&
        t.athleteId == id && t.revision > lastMove => t
    }
