package services.tactics.utils

import services.athlete.objects.{AthleteId, Position}
import services.career.objects.CareerError
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*

private[tactics] object Rehearsal:
  def prepare(board: Board, focus: Option[RuleRef]): Either[CareerError, Rehearsal] =
    val rules = TacticRules.rules(board.draft.entries)
    Either.cond(focus.forall(ref => rules.exists(_._1 == ref)), new Rehearsal(board, rules, focus),
      CareerError.InvalidInput("Focus must reference a rule on the board"))

/** A deterministic illustration for one decision frame. No match events are produced. */
private[tactics] final class Rehearsal private (board: Board, rules: Vector[(RuleRef, Rule)], focus: Option[RuleRef]):
  private val lineup = board.assignments.map(a => a.slotId -> a.athleteId).toMap
  private val placed = board.draft.formation.slots.flatMap(s => lineup.get(s.id).map(id => (s, id)))
  private val points = placed.map((s, id) => id -> s.point).toMap
  private val strikers = placed.collect { case (s, id) if s.position == Position.Striker => id }.toSet
  private val order = placed.map(_._2).zipWithIndex.toMap
  private val byRef = rules.toMap
  private val rank = rules.map(_._1).zipWithIndex.toMap

  private def filterOf(rule: Rule): Option[OffBallFilter] = rule.instruction match
    case Instruction.Support(_, w) => Some(w.self)
    case Instruction.Defend(_, w) => Some(w.self)
    case _ => None

  // Use explicit, hypothetical distances at the tightest relevant inclusive threshold.
  private def candidates: Iterator[Scene] =
    val all = rules.map(_._2)
    val scores = (ScoreState.Level +: all.flatMap(_.score)).distinct
    val lanes = BallLane.values.toVector
    val needsSide = all.exists(r => filterOf(r).exists(_.side.isDefined))
    val defending = all.exists(_.instruction.isInstanceOf[Instruction.Defend])
    val attacking = all.exists(r => !r.instruction.isInstanceOf[Instruction.Defend])
    val distances = placed.flatMap { (slot, id) =>
      all.filter(r => BoardRules.matches(r.target, slot, id)).flatMap(r => filterOf(r).flatMap(_.within))
        .minByOption(_.value).map(DistanceToBall(id, _))
    }
    val holders = placed.sortBy((s, _) => s.position == Position.Goalkeeper)
    val attack = for
      phase <- AttackPhase.values.toVector if attacking
      (slot, id) <- holders
      preferred = BoardRules.laneOf(slot.point)
      lane <- if needsSide then preferred +: lanes.filterNot(_ == preferred) else Vector(preferred)
    yield (PossessionCase.Ours(Some(phase), OwnHolder.Player(id)), Some(lane), Some(id))
    val defence = for
      phase <- DefencePhase.values.toVector if defending
      lane <- if needsSide then lanes.map(Some(_)) else Vector(None)
    yield (PossessionCase.Theirs(Some(phase), Some(true)), lane, None)
    for
      score <- scores.iterator
      (possession, lane, holder) <- (attack ++ defence).iterator
    yield Scene(Some(score), possession, lane, distances.filterNot(d => holder.contains(d.player)))

  def example(ctx: BoardContext): TriggerExample =
    val best = candidates.flatMap { scene =>
      val preview = ctx.evaluate(scene)
      val matched = preview.preferences.filter(_.tendency.isDefined).flatMap(_.effective).distinct.sortBy(rank)
      Option.when(matched.nonEmpty && focus.forall(matched.contains)) {
        val routes = choose(preview, heldDrops(scene, preview).keySet)
        val shown = routes.flatMap(_._1.effective).distinct
        val settledDrop = scene.possession match
          case PossessionCase.Ours(Some(AttackPhase.Settled), _) =>
            matched.exists(ref => run(byRef(ref).instruction).contains(RunKind.DropDeep))
          case _ => false
        val score = (focus.forall(shown.contains), shown.size, routes.size, matched.size, settledDrop)
        (score, TriggerExample(ctx.at, Some(scene), matched))
      }
    }.maxByOption(_._1)
    best.map(_._2).getOrElse(TriggerExample(ctx.at, None, Vector.empty))

  private def run(instruction: Instruction): Option[RunKind] = instruction match
    case Instruction.Support(SupportAction.Run(kind), _) => Some(kind)
    case _ => None

  // Keep the centre-forward beyond the centre circle and ahead of the passer.
  private def dropFloor(scene: Scene): Double = scene.possession match
    case PossessionCase.Ours(_, OwnHolder.Player(id)) => (points(id).x + 5).max(60)
    case _ => 60

  private def heldDrops(scene: Scene, preview: SituationPreview): Map[AthleteId, DropDeepHold] =
    val transition = scene.possession match
      case PossessionCase.Ours(Some(AttackPhase.Transition), _) => true
      case _ => false
    preview.preferences.flatMap { pref =>
      val id = pref.player
      val drops = pref.effective.flatMap(ref => byRef(ref).instruction match
        case Instruction.Support(SupportAction.Run(RunKind.DropDeep), when) => Some(when)
        case _ => None)
      if drops.isEmpty || !pref.tendency.contains(Tendency.Often) then None
      else if transition && !drops.exists(_.phase.contains(AttackPhase.Transition)) then
        Some(id -> DropDeepHold.Transition(id))
      else if strikers(id) && points(id).x < 64 then Some(id -> DropDeepHold.TooDeep(id))
      else if strikers(id) && points(id).x - dropFloor(scene) < 4 then Some(id -> DropDeepHold.NoSpace(id))
      else None
    }.toMap

  // Prefer the requested rule, then board order. Every matching group limit applies.
  private def choose(preview: SituationPreview, held: Set[AthleteId]): Vector[(ActionPreference, Instruction)] =
    val options = preview.preferences.filter(p => p.tendency.contains(Tendency.Often) && p.effective.nonEmpty)
      .sortBy(p => (!focus.exists(p.effective.contains), p.effective.map(rank).min, order(p.player)))
    options.foldLeft(Vector.empty[(ActionPreference, Instruction)]) { (chosen, pref) =>
      val ref = focus.filter(pref.effective.contains).getOrElse(pref.effective.head)
      val instruction = byRef(ref).instruction
      val full = run(instruction).exists { kind =>
        preview.constraints.exists { c =>
          c.limit.kind == kind && c.members.contains(pref.player) &&
            chosen.count((other, i) => run(i).contains(kind) && c.members.contains(other.player)) >= c.limit.maximum.value
        }
      }
      val skipDrop = held(pref.player) && run(instruction).contains(RunKind.DropDeep)
      if skipDrop || full || chosen.exists(_._1.player == pref.player) then chosen
      else chosen :+ (pref, instruction)
    }

  private def point(x: Double, y: Double): FormationPoint =
    FormationPoint(x.max(1).min(99), y.max(1).min(99))

  private def inLane(p: FormationPoint, scene: Scene): FormationPoint =
    scene.ballLane.filterNot(_ == BoardRules.laneOf(p)) match
      case Some(BallLane.Left) => p.copy(y = 19)
      case Some(BallLane.Right) => p.copy(y = 81)
      case Some(BallLane.Centre) => p.copy(y = 50)
      case None => p

  def project(scene: Scene, situation: SituationPreview, opponentBall: Option[FormationPoint] = None): TacticRehearsal =
    val held = heldDrops(scene, situation)
    val chosen = choose(situation, held.keySet)
    val ball = scene.possession match
      case PossessionCase.Ours(_, OwnHolder.Player(id)) => Some(inLane(points(id), scene))
      case PossessionCase.Theirs(_, Some(true)) =>
        val p = chosen.headOption.map(pair => points(pair._1.player)).getOrElse(FormationPoint(36, 50))
        Some(opponentBall.getOrElse(inLane(point(p.x + 10, p.y + (if p.y < 50 then 5 else -5)), scene)))
      case _ => None

    def move(pref: ActionPreference, i: Instruction, runners: Vector[RehearsalPath]): RehearsalPath =
      val start = if i.isInstanceOf[Instruction.WithBall] then ball.get else points(pref.player)
      val x = start.x
      val y = start.y
      val flank = if y < 50 then -1 else 1
      val wing = 50 + flank * 46
      def path(end: FormationPoint, bend: Double = 0, delay: Int = 500, finish: Int = 5100) =
        val via = point((x + end.x) / 2, (y + end.y) / 2 + bend)
        RehearsalPath(pref.player, i, pref.effective, start, via, end, delay, finish)
      i match
        case Instruction.Support(SupportAction.StayWide, _) => path(point(x + 7, wing), flank * 2, finish = 3600)
        case Instruction.Support(SupportAction.Run(RunKind.Overlap), _) =>
          val ahead = ball.fold(x + 22)(p => (p.x + 10).max(x + 18))
          path(point(ahead, wing), flank * 14)
        case Instruction.Support(SupportAction.Run(RunKind.DropDeep), _) =>
          val depth = if strikers(pref.player) then (x - 12).max(dropFloor(scene)) else x - 12
          val towards = ball.fold(y)(p => y + (p.y - y) * .35)
          path(point(depth, towards), flank * 3, finish = 3400)
        case Instruction.Support(SupportAction.Run(RunKind.RunInBehind), _) =>
          path(point(x + 24, y + (50 - y) * .36), flank * 4)
        case Instruction.Defend(DefenceAction.Press, _) =>
          val target = ball.get
          path(point(target.x + (x - target.x) * .22, target.y + (y - target.y) * .22), flank * 2, finish = 3500)
        case Instruction.WithBall(action, _) => action match
          case BallAction.Dribble => path(point(x + 16, y + (50 - y) * .22), -flank * 5)
          case BallAction.ThroughBall =>
            val space = runners.find(p => run(p.instruction).contains(RunKind.RunInBehind) && p.end.x > x)
              .map(_.end).getOrElse(point(x + 29, y - flank * 12))
            path(point(space.x + 3, space.y), -flank * 2, 2100, 4750)
          case BallAction.SwitchPlay => path(point(x + 6, 50 - flank * 40), delay = 1300, finish = 4400)
          case BallAction.Cross => path(point((x + 12).max(84), 50), -flank * 6, 1600, 4450)

    val (passes, movements) = chosen.partition(_._2.isInstanceOf[Instruction.WithBall])
    val runs = movements.map((p, i) => move(p, i, Vector.empty))
    TacticRehearsal(situation, ball, runs ++ passes.map((p, i) => move(p, i, runs)), placed.flatMap((_, id) => held.get(id)))
