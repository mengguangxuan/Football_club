package services.tactics

import cats.data.NonEmptySet
import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import scala.compiletime.testing.typeChecks
import services.athlete.objects.{AthleteId, Attribute, Position, Rating}
import services.tactics.objects.*

object DirectiveTypesTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val backs = Target.Positions(NonEmptySet.of(Position.FullBack))
    val midfield = Target.Positions(NonEmptySet.of(
      Position.DefensiveMidfield, Position.CentralMidfield, Position.AttackingMidfield))
    val minimum = Rating.from(.75f).toOption.get
    val carrier = CarrierFilter(midfield, Map(Attribute.Dribbling -> minimum, Attribute.Vision -> minimum))
    val when = SupportWhen(Some(AttackPhase.Transition), OffBallFilter(Some(RelativeSide.Weak)), Some(carrier))
    val run = Rule(backs, Instruction.Support(SupportAction.Run(RunKind.Overlap), when), Tendency.Often)
    val cross = Rule(backs, Instruction.WithBall(BallAction.Cross), Tendency.Often)
    val wide = Rule(backs, Instruction.Support(SupportAction.StayWide), Tendency.Balanced)
    val close = OffBallFilter(within = Some(Metres.from(5).toOption.get))
    val press = Rule(Target.Everyone, Instruction.Defend(DefenceAction.Press,
      DefenceWhen(Some(DefencePhase.Settled), close)), Tendency.Often, Some(ScoreState.Trailing))
    val cap = RunLimit(backs, RunKind.Overlap, PlayerCount.from(1).toOption.get)
    val forbid = cap.copy(maximum = PlayerCount.from(0).toOption.get)
    val rules = Vector(run, cross, wide, press)
    val directives = TacticalDirectives.from(rules :+ run, Vector(cap, forbid, cap)).toOption.get
    assert(directives.rules == rules && directives.runLimits == Vector(forbid))
    assert(decode[TacticalDirectives](directives.asJson.noSpaces).contains(directives))
    assert(TacticalDirectives.empty.asJson.as[TacticalDirectives].contains(TacticalDirectives.empty))
    val conflict = run.copy(tendency = Tendency.Rarely)
    assert(TacticalDirectives.from(rules :+ conflict, Vector.empty).isLeft)
    assert(directives.asJson.mapObject(_.add("rules", (rules :+ conflict).asJson)).as[TacticalDirectives].isLeft)
    assert(TacticalDirectives.from(rules :+ conflict.copy(score = Some(ScoreState.Level)), Vector.empty).isRight)

    val known = SupportWhen(carrier = Some(CarrierFilter(Target.Everyone)))
    assert(known != SupportWhen() && known.asJson.as[SupportWhen].contains(known))
    assert(carrier.asJson.hcursor.downField("minimums").focus.exists(_.isArray))
    val duplicates = Json.arr(("Dribbling", minimum).asJson, ("dribbling", minimum).asJson)
    assert(carrier.asJson.mapObject(_.add("minimums", duplicates)).as[CarrierFilter].isLeft)
    assert(when.asJson.as[DefenceWhen].isLeft)
    assert(decode[Instruction]("""{"WithBall":{"action":"Cross","carrier":null}}""").isLeft)
    assert(decode[Instruction]("""{"Support":{"action":"Cross","when":{}}}""").isLeft)
    assert(decode[SupportAction]("""{"StayWide":{"kind":"Overlap"}}""").isLeft)
    assert(decode[RunLimit]("""{"group":{"Everyone":{}},"kind":"StayWide","maximum":1}""").isLeft)
    assert(decode[Tendency]("\"always\"").isLeft)

    assert(typeChecks("Instruction.WithBall(BallAction.Cross)"))
    assert(!typeChecks("Instruction.Support(BallAction.Cross)"))
    assert(!typeChecks("SupportWhen(phase = Some(DefencePhase.Transition))"))
    assert(!typeChecks("RunLimit(backs, SupportAction.StayWide, cap.maximum)"))
    assert(!typeChecks("Target.FormationPositions(NonEmptySet.of(AthleteId(\"s1\")))"))
    assert(!typeChecks("OffBallFilter(within = Some(minimum))"))
    assert(!typeChecks("directives.copy(rules = rules :+ conflict)"))
