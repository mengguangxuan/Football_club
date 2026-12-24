package services.system

import cats.data.NonEmptySet
import services.athlete.objects.{Attribute, Position, Rating}
import services.tactics.objects.*

private[system] object CoachPlanFixture:
  private val flank = Target.FormationPositions(NonEmptySet.of(SmokeData.slots(4).id))
  private val holder = CarrierFilter(Target.Positions(NonEmptySet.of(Position.CentralMidfield)),
    Map(Attribute.ShortPass -> Rating.from(.85f).toOption.get))
  private val run = Rule(flank, Instruction.Support(SupportAction.Run(RunKind.Overlap),
    SupportWhen(self = OffBallFilter(Some(RelativeSide.Weak)), carrier = Some(holder))), Tendency.Often)
  private val cross = Rule(flank, Instruction.WithBall(BallAction.Cross), Tendency.Often)
  private val limit = RunLimit(flank, RunKind.Overlap, PlayerCount.from(1).toOption.get)
  private val pressing = Rule(Target.Players(NonEmptySet.of(SmokeData.homeRoster(10).id)),
    Instruction.Defend(DefenceAction.Press, DefenceWhen(self = OffBallFilter(
      within = Some(Metres.from(5).toOption.get)))), Tendency.Often, Some(ScoreState.Trailing))
  val revised = SmokeData.revised.copy(entries = Vector(
    CoachTactic(CoachTacticId.from("overlap").toOption.get, "套上", "弱侧接应并多传中",
      Vector(run, cross), Vector(limit)),
    CoachTactic(CoachTacticId.from("press").toOption.get, "逼抢", "落后时近球压迫",
      Vector(pressing), Vector.empty)))
