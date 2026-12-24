package services.finance.utils

import io.circe.Json
import io.circe.syntax.*
import services.athlete.objects.Athlete
import services.finance.objects.ClubDecision

private[finance] object SellerBrief:
  val role = "卖方体育总监"
  val instructions = """你代表卖方俱乐部，直接给买方主教练回一封简短的中文短信，像真实的转会交涉。
    |询价时选 Asking 或 AskingFirm（要价更高），用该球员的具体特点或队内身价位置解释定价。
    |收到报价后只从可用选项中选 Accepted（同意）、Counter（还价）或 Rejected（拒绝并维持要价）。
    |优先回应本轮留言，结合买方是否加价、双方差距变化说明决定，让买方清楚下一步能做什么。
    |不套用此前回复的句式和理由，不泛谈寻找替代者。只用给出的资料，不编造合同、表现、首发、其他买家或承诺。
    |报价由系统展示。不要写数字、另加条件或透露底价。用一两句话，不写寒暄和署名。""".stripMargin

  def strengths(player: Athlete): Vector[String] =
    val a = player.attributes
    Vector("速度" -> a.physicalVelocity, "耐力" -> a.physicalStamina, "加速" -> a.physicalAcceleration,
      "抢断" -> a.technicalStandingTackle, "防守站位" -> a.mentalDefensivePositioning,
      "控球" -> a.technicalBallControl, "盘带" -> a.technicalDribble, "短传" -> a.technicalShortPass,
      "射门" -> a.technicalShot, "反应" -> a.physicalReaction, "视野" -> a.mentalVision)
      .sortBy(-_._2).take(2).map(_._1)

  def context(player: Athlete, history: Vector[ClubDecision.Transfer], offer: Option[Long],
      previousReplies: Vector[String]): Json =
    val previous = history.headOption
    Json.obj("player" -> player.profile.name.asJson, "strengths" -> strengths(player).asJson,
      "offerEur" -> offer.asJson, "previousAskEur" -> previous.map(_.priceEur).asJson,
      "increaseEur" -> offer.flatMap(n => previous.flatMap(_.offerEur).map(n - _)).asJson,
      "recentRounds" -> history.take(4).reverse.map(d => (d: ClubDecision)).asJson,
      "avoidRepeating" -> previousReplies.asJson)

  def local(player: Athlete, choice: Choice, previous: Option[Long], offer: Option[Long]): String =
    val name = player.profile.name
    val skills = strengths(player).mkString("和")
    choice.code match
      case "Asking" => s"我们看重 $name 的$skills。如果你们对他的估值不同，可以先报个价。"
      case "Rejected" if offer.exists(n => previous.exists(n <= _)) =>
        s"你们没有提高对 $name 的报价，我们维持原来的要价。"
      case "Rejected" => s"这份报价离我们对 $name 的估值还有距离。请提高报价再谈。"
      case "Counter" if offer.exists(n => previous.exists(n > _)) =>
        s"看到了你们对 $name 的加价，我们也愿意往中间靠一靠。请看最新要价。"
      case "Counter" => s"这个价格我们还不能接受。请看看这份还价，能否缩小双方的差距？"
      case "Accepted" => s"双方对 $name 的转会费已达成一致，等你们确认签入。"
      case _ => choice.explanation
