package services.tactics

import cats.data.NonEmptySet
import io.circe.syntax.*
import services.system.SmokeData.*
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.tactics.utils.{BoardRules, TacticRules}
import services.timeline.objects.ReadAt

object SituationTest:
  def verify(): Unit =
    val at = ReadAt(world, 0L, start)
    val passer = homeRoster(5).id
    val runner = homeRoster(9).id
    val who = Target.Players(NonEmptySet.of(passer))
    val to = Target.Players(NonEmptySet.of(runner))
    val send = Rule(who, Instruction.WithBall(BallAction.ThroughBall), Tendency.Often)
    val sprint = Rule(to, Instruction.Support(SupportAction.Run(RunKind.RunInBehind),
      SupportWhen(carrier = Some(CarrierFilter(who)))), Tendency.Often)
    val cover = send.copy(target = Target.Everyone, tendency = Tendency.Rarely)
    def cap(n: Int) = RunLimit(to, RunKind.RunInBehind, PlayerCount.from(n).toOption.get)
    def entry(id: String, rows: Vector[Rule], limits: Vector[RunLimit] = Vector.empty) =
      CoachTactic(CoachTacticId.from(id).toOption.get, id, "配合", rows, limits)
    val first = entry("pair", Vector(send, sprint), Vector(cap(1)))
    val second = entry("cover", Vector(send, cover), Vector(cap(0)))
    val entries = Vector(first, second)
    val candidate = tactic.copy(entries = entries)
    val draft = TacticDraft(candidate.formation, candidate.instructions, entries)
    val board = Board(draft, a.lineup.starters)
    val ready = TacticRules.review(candidate, None, None).asInstanceOf[TacticReview.Ready]
    assert(ready.directives.rules.size == 3 && ready.sources.rules.head.length == 2)
    assert(ready.sources.limits.head.length == 2)
    assert((ready: TacticReview).asJson.as[TacticReview].isRight)
    val scene = Scene(Some(ScoreState.Level), PossessionCase.Ours(Some(AttackPhase.Transition),
      OwnHolder.Player(passer)), None, Vector.empty)
    def test(s: Scene) = BoardRules.preview(at, board, s, homeRoster, ready)
    val hits = test(scene)
    assert(hits.evaluations.take(2).forall(_.status == EvaluationStatus.Matched))
    val pass = hits.preferences.find(_.player == passer).get
    assert(pass.tendency.contains(Tendency.Often) && pass.overridden.size == 1 && pass.effective.size == 2)
    assert(hits.constraints.head.prohibited && hits.constraints.head.members == Vector(runner))
    assert(test(scene.copy(possession = PossessionCase.Ours(None, OwnHolder.InFlight)))
      .evaluations.take(2).forall(_.status == EvaluationStatus.Missed))
    assert(test(scene.copy(possession = PossessionCase.Unknown))
      .evaluations.take(2).forall(_.status == EvaluationStatus.Unknown))
    val bad = second.copy(rules = Vector(send.copy(tendency = Tendency.Rarely)))
    val result = TacticRules.review(candidate.copy(entries = Vector(first,bad)), None, None)
    assert(result.asInstanceOf[TacticReview.Rejected].problems.head ==
      TacticProblem.ConflictingRules(RuleRef(first.id,0),RuleRef(second.id,0)))
    val defend = Rule(to, Instruction.Defend(DefenceAction.Press,
      DefenceWhen(self = OffBallFilter(within = Some(Metres.from(5).toOption.get)))), Tendency.Often)
    val defendEntries = Vector(entry("press", Vector(defend)))
    val defence = TacticRules.review(candidate.copy(entries = defendEntries), None, None).asInstanceOf[TacticReview.Ready]
    def pressure(distance: Vector[DistanceToBall]) = BoardRules.preview(at,
      board.copy(draft = draft.copy(entries = defendEntries)),
      scene.copy(possession = PossessionCase.Theirs(None, Some(true)), distances = distance), homeRoster, defence)
      .evaluations.head.status
    def metres(n: Double) = Vector(DistanceToBall(runner, Metres.from(n).toOption.get))
    assert(pressure(metres(5)) == EvaluationStatus.Matched)
    assert(pressure(metres(5.1)) == EvaluationStatus.Missed)
    assert(pressure(Vector.empty) == EvaluationStatus.Unknown)
    assert(BoardRules.checkScene(board, scene.copy(distances = metres(1) ++ metres(2))).isLeft)
    assert(BoardRules.validate(tactic.formation, a.lineup.starters :+ a.lineup.starters.head,
      homeRoster.map(_.id).toSet).isLeft)
