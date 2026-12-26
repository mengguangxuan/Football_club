package services.tactics

import cats.data.NonEmptySet
import io.circe.syntax.*
import services.system.SmokeData.*
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.tactics.utils.{BoardContext, BoardRules, Rehearsal, TacticRules}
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

    def prepare(row: CoachTactic, focus: Option[RuleRef] = None) =
      val draftBoard = board.copy(draft = draft.copy(entries = Vector(row)))
      val review = TacticRules.review(candidate.copy(entries = Vector(row)), None, None).asInstanceOf[TacticReview.Ready]
      val context = BoardContext(at, draftBoard, homeRoster, review)
      val rehearsal = Rehearsal.prepare(draftBoard, focus).toOption.get
      val found = rehearsal.example(context)
      assert(found == rehearsal.example(context))
      val example = found.scene.get
      assert(BoardRules.checkScene(draftBoard, example).isRight)
      val animation = rehearsal.project(example, context.evaluate(example))
      assert(animation.paths.flatMap(p => Vector(p.start,p.via,p.end))
        .forall(p => p.x >= 0 && p.x <= 100 && p.y >= 0 && p.y <= 100))
      assert(animation.paths.forall(p => p.startMs >= 0 && p.endMs > p.startMs))
      (found, animation)

    val blocked = Rehearsal.prepare(board,None).toOption.get
    assert(blocked.project(scene, hits).paths.map(_.player) == Vector(passer))
    assert(blocked.project(scene, hits).paths.head.sources.size == 2)
    assert(blocked.project(scene.copy(possession = PossessionCase.Unknown),
      test(scene.copy(possession = PossessionCase.Unknown))).paths.isEmpty)
    val (pressureExample, rush) = prepare(defendEntries.head)
    assert(pressureExample.scene.get.distances == metres(5) && rush.paths.map(_.player) == Vector(runner))

    def support(n: Int, action: SupportAction) = sprint.copy(target = Target.Players(NonEmptySet.of(homeRoster(n).id)),
      instruction = Instruction.Support(action, SupportWhen(carrier = Some(CarrierFilter(who)))))
    val drop = support(10, SupportAction.Run(RunKind.DropDeep))
    val wide = support(8, SupportAction.StayWide)
    val pair = first.copy(rules = Vector(send, sprint, drop, wide))
    val (trigger, animation) = prepare(pair)
    assert(trigger.matched.size == 4 && trigger.scene.get.possession ==
      PossessionCase.Ours(Some(AttackPhase.Settled), OwnHolder.Player(passer)))
    val paths = animation.paths.map(p => p.player -> p).toMap
    assert(paths.size == 4 && animation.ball.contains(paths(passer).start))
    assert(paths(runner).end.x > paths(runner).start.x && paths(homeRoster(10).id).end.x < paths(homeRoster(10).id).start.x)
    assert(paths(passer).end.y == paths(runner).end.y && paths(passer).startMs > paths(runner).startMs)
    val striker = homeRoster(10).id
    def positioned(x: Double, ballX: Double, phase: AttackPhase, rule: Rule = drop) =
      val formation = draft.formation.copy(slots = slots.updated(10,slots(10).copy(point = FormationPoint(x,50)))
        .updated(5,slots(5).copy(point = FormationPoint(ballX,45))))
      val trial = board.copy(draft = draft.copy(formation = formation, entries = Vector(entry("link", Vector(rule)))))
      val state = scene.copy(possession = PossessionCase.Ours(Some(phase),OwnHolder.Player(passer)))
      val ok = TacticRules.review(candidate.copy(formation = formation, entries = trial.draft.entries),
        None, None).asInstanceOf[TacticReview.Ready]
      Rehearsal.prepare(trial,None).toOption.get.project(state, BoardRules.preview(at,trial,state,homeRoster,ok))
    val transition = positioned(80,45,AttackPhase.Transition)
    assert(transition.paths.isEmpty && transition.heldDrops == Vector(DropDeepHold.Transition(striker)))
    assert(transition.situation.preferences.head.tendency.contains(Tendency.Often))
    assert(positioned(49,29,AttackPhase.Settled).heldDrops == Vector(DropDeepHold.TooDeep(striker)))
    assert(positioned(78,75,AttackPhase.Settled).heldDrops == Vector(DropDeepHold.NoSpace(striker)))
    val link = positioned(76,65,AttackPhase.Settled).paths.head
    assert(link.start.x == 76 && link.end.x == 70 && link.end.y < link.start.y)
    val explicit = drop.copy(instruction = Instruction.Support(SupportAction.Run(RunKind.DropDeep),
      SupportWhen(phase = Some(AttackPhase.Transition))))
    assert(positioned(80,40,AttackPhase.Transition,explicit).paths.head.end.x == 68)
    assert(positioned(49,29,AttackPhase.Transition,explicit).paths.isEmpty)
    val overlap = support(8, SupportAction.Run(RunKind.Overlap))
    val competing = pair.copy(rules = Vector(overlap, wide))
    assert(prepare(competing)._2.paths.map(_.instruction) == Vector(overlap.instruction))
    assert(prepare(competing, Some(RuleRef(pair.id,1)))._2.paths.map(_.instruction) == Vector(wide.instruction))
    val group = first.copy(rules = Vector(sprint.copy(target = Target.Everyone)),
      runLimits = Vector(cap(1).copy(group = Target.Everyone)))
    assert(prepare(group)._2.paths.size == 1)
    assert(prepare(first.copy(rules = Vector(cover)))._2.paths.isEmpty)
    BallAction.values.foreach { action =>
      val i = Instruction.WithBall(action, Some(AttackPhase.Settled))
      val (demo, playback) = prepare(first.copy(rules = Vector(send.copy(instruction = i, score = Some(ScoreState.Trailing)))))
      assert(demo.scene.exists(s => s.score.contains(ScoreState.Trailing) &&
        s.possession == PossessionCase.Ours(Some(AttackPhase.Settled), OwnHolder.Player(passer))))
      assert(playback.paths.map(_.instruction) == Vector(i))
    }
