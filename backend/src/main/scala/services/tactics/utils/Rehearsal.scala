package services.tactics.utils

import services.athlete.objects.Position
import services.career.objects.CareerError
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*

private[tactics] object Rehearsal:
  def prepare(board: Board, focus: Option[RuleRef]): Either[CareerError, Rehearsal] =
    val rules = TacticRules.rules(board.draft.entries)
    Either.cond(focus.forall(ref => rules.exists(_._1 == ref)), new Rehearsal(board, rules, focus),
      CareerError.InvalidInput("Focus must reference a rule on the board"))

  /** A hypothetical distance or lane cannot move the ball inside GRF. Derive
    * the initial board reading from the actual touch and the supplied spots. */
  def startScene(board: Board, scene: Scene, setup: RehearsalSetup): Either[CareerError, Scene] =
    val sides = Vector(setup.players, setup.opponents)
    val valid = sides.forall(line => line.size == 11 && line.forall { s =>
      val p = s.point
      p.x >= 0 && p.x <= 100 && p.y >= 0 && p.y <= 100 &&
        s.velocity.forall(v => math.hypot(v.x,v.y) <= 12)
    })
    if !valid || board.assignments.size != 11 || scene.score.isEmpty || setup.seed < 0 then
      Left(CareerError.InvalidInput("请确定比分并为双方各设置 11 名球员和有效站位。"))
    else
      val assigned = board.assignments.map(a => a.slotId -> a.athleteId).toMap
      val ids = board.draft.formation.slots.map(s => assigned(s.id))
      val carrier = scene.possession match
        case PossessionCase.Ours(Some(_), OwnHolder.Player(id)) if setup.opponentHolder.isEmpty =>
          setup.players.lift(ids.indexOf(id))
        case PossessionCase.Theirs(Some(_), Some(true)) => setup.opponentHolder.flatMap(setup.opponents.lift)
        case _ => None
      carrier.toRight(CareerError.InvalidInput("请指定攻防阶段和一名持球人。")).map { player =>
        val ball = player.point
        val distances = ids.zip(setup.players).map { (id, s) =>
          val metres = math.hypot((ball.x-s.point.x)*1.1,(ball.y-s.point.y)*.72)
          DistanceToBall(id,Metres.from(metres).toOption.get)
        }
        scene.copy(ballLane = Some(BoardRules.laneOf(ball)), distances = distances)
      }

/** Find examples only. GRF alone selects routes and actions. */
private[tactics] final class Rehearsal private (board: Board, rules: Vector[(RuleRef, Rule)], focus: Option[RuleRef]):
  private val lineup = board.assignments.map(a => a.slotId -> a.athleteId).toMap
  private val placed = board.draft.formation.slots.flatMap(s => lineup.get(s.id).map(id => (s, id)))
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
        val explicit = matched.count { ref =>
          byRef(ref).instruction match
            case Instruction.WithBall(_, phase) => phase.isDefined
            case Instruction.Support(_, when) => when.phase.isDefined
            case Instruction.Defend(_, when) => when.phase.isDefined
        }
        val settledDrop = scene.possession match
          case PossessionCase.Ours(Some(AttackPhase.Settled), _) =>
            matched.exists(ref => byRef(ref).instruction match
              case Instruction.Support(SupportAction.Run(RunKind.DropDeep), _) => true
              case _ => false)
          case _ => false
        val score = (matched.size, explicit, settledDrop)
        (score, TriggerExample(ctx.at, Some(scene), matched))
      }
    }.maxByOption(_._1)
    best.map(_._2).getOrElse(TriggerExample(ctx.at, None, Vector.empty))
