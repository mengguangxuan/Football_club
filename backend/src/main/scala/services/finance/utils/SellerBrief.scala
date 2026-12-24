package services.finance.utils

import io.circe.Json
import io.circe.syntax.*
import services.athlete.objects.Athlete
import services.finance.objects.ClubDecision

private[finance] object SellerBrief:
  val role = "卖方体育总监"
  val instructions = """你是卖方体育总监，和另一家俱乐部的主教练用中文发消息。直接说你肯不肯卖、什么价能谈。
    |只选给出的选项。Asking 是开价，AskingFirm 是更高的开价，Accepted 是成交，Counter 是还价，Rejected 是拒绝。
    |首次询价可简短说说为什么舍不得放人。收到报价后就谈钱，不再介绍球员能力或队内排名。
    |对方有具体问题就接着他的话说。对方加价后，直接说你还能让多少或坚持什么价。没加价就不必客套。
    |要说价格时写【价】，代表选中选项的欧元总价，自带单位。不要自己写金额或数字。不要声称这是底价或最后通牒。
    |一句短话就够了，最多两句。不要致谢、复述谈判进程、分析差距、指导操作或提及系统。不要编造其他买家、合同或条款。""".stripMargin

  private val boilerplate = List("系统", "操作", "点击", "推进", "差距缩小", "缩小差距", "感谢",
    "最新要价", "请查看", "请看", "贵方", "AI", "；", "选项", "进一步", "【价】欧元")

  def usable(text: String): Boolean =
    text.nonEmpty && !text.exists(_.isDigit) && text.length <= 60 && !boilerplate.exists(text.contains) &&
      !text.replace("【价】", "").exists(c => "【】{}<>".indexOf(c) >= 0)

  def price(amount: Long): String =
    if amount % 10000 == 0 then s"${amount / 10000}万欧元" else s"${amount}欧元"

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
    Json.obj("player" -> player.profile.name.asJson,
      "strengths" -> Option.when(offer.isEmpty)(strengths(player)).asJson,
      "offerEur" -> offer.asJson, "previousAskEur" -> previous.map(_.priceEur).asJson,
      "increaseEur" -> offer.flatMap(n => previous.flatMap(_.offerEur).map(n - _)).asJson,
      "recentRounds" -> history.take(4).reverse.map(d => Json.obj(
        "offer" -> d.offerEur.asJson, "buyerMessage" -> d.reason.asJson,
        "decision" -> d.status.asJson, "price" -> d.priceEur.asJson)).asJson,
      "avoidRepeating" -> previousReplies.filterNot(r => boilerplate.exists(r.contains)).asJson)

  def local(player: Athlete, choice: Choice, previous: Option[Long], offer: Option[Long]): String =
    val name = player.profile.name
    val fee = price(choice.amount)
    choice.code match
      case "Asking" => s"$name 可以谈。我们要$fee。"
      case "Rejected" if offer.exists(n => previous.exists(n <= _)) =>
        "你们不加价的话，那就先谈到这儿吧。"
      case "Rejected" => s"这个价太低了。我们还是要$fee。"
      case "Counter" if offer.exists(n => previous.exists(n > _)) =>
        s"那我们也让一步。$fee，能接受吗？"
      case "Counter" => s"你们能出到${fee}吗？"
      case "Accepted" => "行，转会费就这么定了。"
      case _ => choice.explanation
