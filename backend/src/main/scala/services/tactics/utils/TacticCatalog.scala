package services.tactics.utils

import io.circe.Json
import io.circe.syntax.*
import services.athlete.objects.{Attribute, Position}
import services.tactics.objects.*
import services.tactics.objects.apiTypes.TacticCapabilities

/** T30 exposes the editor contract. T51 projects the same actions into the
  * model's flat rule format, without unrelated sliders or engine diagnostics. */
private[tactics] object TacticCatalog:
  val capabilities = TacticCapabilities(1, BallAction.values.toVector,
    RunKind.values.toVector.map(SupportAction.Run.apply) :+ SupportAction.StayWide,
    DefenceAction.values.toVector, RunKind.values.toVector, Tendency.values.toVector,
    ScoreState.values.toVector, AttackPhase.values.toVector, DefencePhase.values.toVector,
    RelativeSide.values.toVector, Attribute.values.toVector, Position.values.toVector,
    TeamInstructions.default, Vector("phase"), Vector("phase", "self", "carrier"), Vector("phase", "self"),
    11, TacticRules.maxRules, TacticRules.maxLimits, .01f, 1f, engineVerified = false)

  type Action = BallAction | SupportAction | DefenceAction

  private def name(action: Action): String = action match
    case SupportAction.Run(kind) => kind.productPrefix
    case other => other.productPrefix

  private val actions: Vector[Action] =
    capabilities.withBall ++ capabilities.support ++ capabilities.defend
  val names: Vector[String] = actions.map(name)
  val byName: Map[String, Action] = names.zip(actions).toMap
  require(byName.size == actions.size, "Each tactical action needs a distinct wire name")

  private def explain(action: Action): Json =
    def entry(meaning: String, example: String, counterexample: String) = Json.obj(
      "meaning" -> meaning.asJson, "example" -> example.asJson, "counterexample" -> counterexample.asJson)
    action match
      case BallAction.Cross =>
        entry("从边路向门前传中", "阵地战边锋多传中 → Winger，Settled", "要求每次传中都落到中锋脚下")
      case BallAction.SwitchPlay =>
        entry("把进攻转移到另一侧", "落后时中前卫多转移 → CentralMidfield，Trailing", "指定转移球必须由某人接到")
      case BallAction.Dribble =>
        entry("本人带球推进或尝试过人", "边锋少盘带 → Winger，Rarely", "要求带球恰好十米后射门")
      case BallAction.ThroughBall =>
        entry("向防线身后或空当送直塞", "转换进攻时前腰多直塞 → AttackingMidfield，Transition", "只准直塞给指定队友")
      case SupportAction.Run(RunKind.Overlap) =>
        entry("绕到队友外侧套边前插", "边锋持球时强侧边后卫套上 → FullBack，Strong，carrier 为 Winger", "套上接到分球后必须立即传中")
      case SupportAction.Run(RunKind.DropDeep) =>
        entry("进攻中无球球员回撤靠近球，提供接应点", "中锋回撤接应 → Positions [Striker]，Often，phase Any，carrier None",
          "丢球后回防保护中卫，属于防守落位")
      case SupportAction.Run(RunKind.RunInBehind) =>
        entry("向对方防线身后前插", "前腰持球时中锋打身后 → Striker，carrier 为 AttackingMidfield", "仅在上一次传球失败后才启动")
      case SupportAction.StayWide =>
        entry("横向拉开，保持进攻宽度", "弱侧边锋拉宽 → Winger，Weak", "强制站在距边线一米处")
      case DefenceAction.Press =>
        entry("上前逼抢对方持球人", "转换防守时中锋离球八米内反抢 → Striker，Transition，within 8", "指定全程盯防某名对手")

  private def branch(possession: String, phases: Vector[String], fields: Vector[String],
      available: Vector[Action]): Json =
    val conditions = fields.flatMap {
      case "self" => Vector("side", "within")
      case "carrier" => Vector("carrier", "minimums")
      case field => Vector(field)
    }
    Json.obj("possession" -> possession.asJson, "phases" -> ("Any" +: phases).asJson,
      "conditions" -> ("score" +: conditions).asJson,
      "actions" -> Json.fromFields(available.map(a => name(a) -> explain(a))))

  lazy val forCoach: Json =
    val c = capabilities
    val attack = c.attackPhases.map(_.productPrefix)
    Json.obj(
      "WithBall" -> branch("本人持球进攻", attack, c.withBallFields, c.withBall),
      "Support" -> branch("本方控球，执行人无球接应", attack, c.supportFields, c.support),
      "Defend" -> branch("对方控球，本方防守", c.defencePhases.map(_.productPrefix), c.defendFields, c.defend),
      "positions" -> c.positions.asJson, "tendencies" -> c.tendencies.asJson, "scores" -> c.scores.asJson,
      "sides" -> c.sides.asJson, "attributes" -> c.attributes.asJson, "limitKinds" -> c.runKinds.asJson,
      "maxPlayers" -> c.maxPlayers.asJson, "maxRules" -> c.maxRules.asJson, "maxLimits" -> c.maxLimits.asJson,
      "minRating" -> c.minRating.asJson, "maxRating" -> c.maxRating.asJson)
