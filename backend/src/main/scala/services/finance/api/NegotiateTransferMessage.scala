package services.finance.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.athlete.api.GetAthletesMessage
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.finance.objects.{ClubDecision, NegotiationStatus}
import services.finance.objects.apiTypes.ClubFinances
import services.finance.utils.{BoardPolicy, DecisionOptions, DecisionRules, SellerBrief, SellingPolicy}
import services.squad.api.GetRegisteredSquadMessage
import services.squad.objects.{Team, TeamId}
import services.timeline.objects.{ReadAt, TimelineCommand}

final case class NegotiateTransferMessage(write: WorldWrite, actor: String, teamId: TeamId,
    seller: TeamId, athleteId: AthleteId, offerEur: Option[Long], reason: String) extends DecisionRequest:
  def kind = TimelineCommand.NegotiateTransfer
  def key = Json.obj("teamId" -> teamId.asJson, "seller" -> seller.asJson, "athleteId" -> athleteId.asJson,
    "offerEur" -> offerEur.asJson, "reason" -> reason.asJson)

  private[finance] def prepare(c: Connection, at: ReadAt, teams: Vector[Team], state: ClubFinances, choose: DecisionOptions.Chooser) =
    val history = DecisionRules.history(state, teamId, seller, athleteId)
    val last = history.headOption
    for
      source <- EitherT(GetRegisteredSquadMessage(at, seller, at.instant).plan(c))
      _ <- EitherT.cond[IO](seller != teamId && source.members(athleteId) && source.members.size > 11,
        (), CareerError.InvalidState("卖方或球员归属不符，或卖方阵容人数不足"))
      _ <- EitherT.cond[IO](last.isDefined == offerEur.isDefined &&
        !last.exists(_.status == NegotiationStatus.Accepted), (), CareerError.InvalidState("请核对当前谈判阶段"))
      _ <- EitherT.cond[IO](offerEur.forall(n => n > 0 && last.exists(_.priceEur >= n) &&
        state.budgets.exists(b => b.teamId == teamId && b.availableEur >= n)), (),
        CareerError.InvalidInput("报价必须为正数，且不能超过预算或卖方要价"))
      players <- EitherT(GetAthletesMessage(at, Set(athleteId)).plan(c))
      policy <- EitherT.liftF(BoardPolicy.load)
      value = policy.fee(athleteId)
      higher = source.members.count(id => policy.fee(id) > value)
      options = SellingPolicy.options(value, higher, last.map(_.priceEur), offerEur)
      recent = state.decisions.collect {
        case t: ClubDecision.Transfer if t.seller == seller && t.buyer == teamId => t.reply
      }.take(3)
      facts = SellerBrief.context(players.head, history, offerEur, recent).deepMerge(Json.obj(
        "buyer" -> teams.find(_.id == teamId).map(_.name).asJson,
        "seller" -> teams.find(_.id == seller).map(_.name).asJson,
        "valueEur" -> value.asJson, "moreValuableTeammates" -> higher.asJson))
      decision <- EitherT.liftF(choose(SellerBrief.role, reason, facts, options))
    yield decision.map[ClubDecision] { (choice, message, generated) =>
      val rendered = message.replace("【价】", SellerBrief.price(choice.amount))
      val ai = generated && SellerBrief.usable(message) && !recent.contains(rendered)
      val reply = if ai then rendered else SellerBrief.local(players.head, choice, last.flatMap(_.offerEur), offerEur)
      ClubDecision.Transfer(at.revision + 1, teamId, seller, athleteId, offerEur,
        if offerEur.isEmpty then NegotiationStatus.Asking else NegotiationStatus.valueOf(choice.code), choice.amount, reason, reply, ai)
    }

object NegotiateTransferMessage:
  given Decoder[NegotiateTransferMessage] = deriveDecoder
  given Encoder[NegotiateTransferMessage] = deriveEncoder
