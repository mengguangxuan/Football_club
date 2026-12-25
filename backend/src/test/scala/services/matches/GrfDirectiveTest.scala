package services.matches

import cats.data.NonEmptySet
import io.circe.syntax.*
import services.athlete.objects.{Attribute, Position, Rating}
import services.matches.objects.*
import services.matches.utils.grf.GrfRequestBuilder.*
import services.matches.utils.grf.protocol.GrfDirectives
import services.system.SmokeData.*
import services.tactics.objects.*

object GrfDirectiveTest:
  def main(args: Array[String]): Unit = verify()
  def verify(): Unit =
    val backs = Target.FormationPositions(NonEmptySet.of(slots(1).id, slots(4).id))
    val carrier = CarrierFilter(Target.Positions(NonEmptySet.of(Position.CentralMidfield)),
      Map(Attribute.ShortPass -> Rating.from(.85f).toOption.get))
    val run = Rule(backs, Instruction.Support(SupportAction.Run(RunKind.Overlap),
      SupportWhen(self = OffBallFilter(Some(RelativeSide.Weak)), carrier = Some(carrier))), Tendency.Often)
    val press = Rule(Target.Players(NonEmptySet.of(substitute)),
      Instruction.Defend(DefenceAction.Press), Tendency.Often, Some(ScoreState.Trailing))
    def limit(n: Int) = RunLimit(backs, RunKind.Overlap, PlayerCount.from(n).toOption.get)
    val first = CoachTactic(CoachTacticId.from("r").toOption.get, "套上", "弱侧套上", Vector(run), Vector(limit(1)))
    val second = CoachTactic(CoachTacticId.from("p").toOption.get, "压迫", "替补压迫", Vector(press, run), Vector(limit(0)))
    val chosen = tactic.copy(entries = Vector(first, second))
    assert(chosen.asJson.as[Tactic].contains(chosen))
    assert(chosen.sourcesOf(run) == Vector(RuleRef(first.id, 0), RuleRef(second.id, 1)))
    assert(chosen.sourcesOf(limit(0)) == Vector(LimitRef(first.id, 0), LimitRef(second.id, 0)))
    val frozen = homeRoster.map(a => a.id -> a.attributes).toMap
    val plan = MatchPlan(home, None, chosen, a.lineup)
    val ids = roster(plan)
    val data = GrfDirectives.compile(chosen, ids, frozen).asJson.hcursor
    val rules = data.downField("rules")
    assert(rules.values.get.size == 2)
    val support = rules.downArray.downField("instruction")
    assert(support.get[String]("action").contains("Overlap"))
    assert(support.downField("carrier").get[Vector[Int]]("qualified").contains(Vector(5)))
    assert(support.downField("carrier").downField("who").get[Vector[Int]]("indices").contains(Vector(5,6,7)))
    assert(rules.downN(1).downField("target").get[Vector[Int]]("indices").contains(Vector(11)))
    assert(data.downField("limits").downArray.get[Int]("maximum").contains(0))
    val clear = change(0, ids, plan, plan.copy(tactic = tactic), frozen).get
    assert(clear.directives.exists(d => d.rules.isEmpty && d.limits.isEmpty))
    val relaxed = chosen.copy(entries = Vector(first, second.copy(runLimits = Vector.empty)))
    assert(change(0, ids, plan, plan.copy(tactic = relaxed), frozen).get.directives.isDefined)
    assert(change(0, ids, plan, plan.copy(tactic = chosen.copy(version = 2)), frozen).isEmpty)

    val passer = Target.Players(NonEmptySet.of(ids(5)))
    val runner = Target.Players(NonEmptySet.of(ids(9)))
    val send = Rule(passer, Instruction.WithBall(BallAction.ThroughBall), Tendency.Often)
    val sprint = Rule(runner, Instruction.Support(SupportAction.Run(RunKind.RunInBehind),
      SupportWhen(carrier = Some(CarrierFilter(passer)))), Tendency.Often)
    val pair = first.copy(rules = Vector(send, sprint), runLimits = Vector.empty)
    val paired = tactic.copy(entries = Vector(pair))
    assert(paired.asJson.as[Tactic].contains(paired))
    val compiled = GrfDirectives.compile(paired, ids, frozen).asJson.hcursor.downField("rules")
    assert(compiled.downN(0).downField("instruction").get[String]("action").contains("ThroughBall"))
    val behind = compiled.downN(1).downField("instruction")
    assert(behind.get[String]("action").contains("RunInBehind"))
    assert(behind.downField("carrier").downField("who").get[Vector[Int]]("indices").contains(Vector(5)))
