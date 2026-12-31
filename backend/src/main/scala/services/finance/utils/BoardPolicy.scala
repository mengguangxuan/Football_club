package services.finance.utils

import cats.effect.IO
import java.time.{Instant, ZoneId}
import io.circe.parser.parse
import scala.io.Source
import scala.util.Using
import services.finance.objects.{ClubAccounts, TransferBudget, TransferPayment}
import services.squad.objects.{BoardAmbition, Team, TeamId}
import services.athlete.objects.AthleteId

private[finance] object BoardPolicy:
  val salePercent = 80
  val unpricedFeeEur = 1000000L

  def season(instant: Instant): Int = instant.atZone(ZoneId.of("Asia/Shanghai")).minusMonths(6).getYear

  // Read the bundled snapshot once. Only running this IO can initialize it.
  val load: IO[BoardPolicy] =
    lazy val snapshot =
      def resource(file: String) =
        Using.resource(Source.fromResource(file, getClass.getClassLoader)) { input =>
          parse(input.mkString).fold(throw _, identity)
        }
      val clubs = resource("club-finances.json").hcursor.get[Vector[ClubAccounts]]("clubs").fold(throw _, identity)
      require(clubs.map(_.teamId).distinct.size == 20 && clubs.size == 20)
      val marketValues = resource("market-squads.json").as[Map[String, Long]].fold(throw _, identity)
      val prices = resource("marketValues.json").asObject.get.toMap.map { (key, value) =>
        val fee = value.hcursor.get[Long]("eur").fold(throw _, identity)
        require(fee > 0)
        key -> fee
      }
      new BoardPolicy(clubs.map(a => a.teamId -> a).toMap, marketValues, prices)
    IO.blocking(snapshot)

private[finance] final class BoardPolicy private (
    accounts: Map[TeamId, ClubAccounts], marketValues: Map[String, Long], prices: Map[String, Long]):
  def fee(id: AthleteId): Long = prices.getOrElse(id.value, BoardPolicy.unpricedFeeEur)

  private def euros(gbp: Long): Long = gbp * 115 / 100

  def budget(team: Team, year: Int, danger: Boolean, payments: Vector[TransferPayment]): TransferBudget =
    val data = accounts.get(team.id)
    val estimate = marketValues.get(team.id.value).fold(25000000L)(total =>
      (total / 10).max(5000000L).min(150000000L))
    val annual = data.fold(estimate) { a =>
      val income = a.revenueGbp.max(155000000L)
      val percent = if a.wagesGbp * 100 > income * 80 then 18 else 22
      euros(income * percent / 100)
    }
    val summer = data.filter(_ => year == 2026).fold(0L)(a => euros(a.boughtGbp - a.soldGbp))
    val support = (annual / 4 - (annual - summer)).max(0L)
    val emergency = if year == 2026 && danger && team.board.exists(_.ambition == BoardAmbition.AvoidRelegation)
      then euros(20000000L) else 0L
    val spent = payments.iterator.filter(_.buyer == team.id).map(_.feeEur).sum
    val returned = payments.iterator.filter(_.seller == team.id).map(_.creditedEur).sum
    TransferBudget(team.id, data, annual, summer, support, emergency, spent, returned,
      annual - summer + support + emergency - spent + returned)
