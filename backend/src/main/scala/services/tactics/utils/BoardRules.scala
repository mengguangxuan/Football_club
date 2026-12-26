package services.tactics.utils

import services.athlete.objects.{Athlete, AthleteId, Position}
import services.career.objects.CareerError
import services.matches.objects.LineupAssignment
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*
import services.timeline.objects.ReadAt

/** A hypothetical decision frame. No GRF commands, route allocation or match writes. */
private[tactics] object BoardRules:
  def validate(formation: Formation, assignments: Vector[LineupAssignment],
      members: Set[AthleteId]): Either[CareerError, Unit] =
    val slots = assignments.map(_.slotId)
    val people = assignments.map(_.athleteId)
    Either.cond(TacticRules.formationProblems(formation).isEmpty &&
      slots.distinct.size == slots.size && slots.forall(id => formation.slots.exists(_.id == id)) &&
      people.distinct.size == people.size && people.forall(members), (),
      CareerError.InvalidInput("Invalid formation, duplicate assignment or unknown team member"))

  def checkScene(board: Board, scene: Scene): Either[CareerError, Unit] =
    val players = board.assignments.map(_.athleteId).toSet
    val distances = scene.distances.map(_.player)
    val holderValid = scene.possession match
      case PossessionCase.Ours(_, OwnHolder.Player(id)) => players(id)
      case _ => true
    Either.cond(holderValid && distances.distinct.size == distances.size && distances.forall(players), (),
      CareerError.InvalidInput("Holder and distances must reference assigned players without duplicates"))

  private def action(i: Instruction): String = i match
    case Instruction.WithBall(a, _) => a.productPrefix
    case Instruction.Support(SupportAction.Run(a), _) => a.productPrefix
    case Instruction.Support(SupportAction.StayWide, _) => "StayWide"
    case Instruction.Defend(a, _) => a.productPrefix

  private def priority(rule: Rule): Int =
    val scope = rule.target match
      case Target.Everyone => 0
      case Target.Positions(_) => 1
      case Target.FormationPositions(_) => 2
      case Target.Players(_) => 3
    val conditioned = rule.instruction match
      case Instruction.WithBall(_, phase) => phase.nonEmpty
      case Instruction.Support(_, when) => when != SupportWhen()
      case Instruction.Defend(_, when) => when != DefenceWhen()
    scope * 2 + (if conditioned || rule.score.nonEmpty then 1 else 0)

  private def resolve(rows: Vector[(RuleEvaluation, Rule)]): ActionPreference =
    val hits = rows.filter(_._1.status == EvaluationStatus.Matched)
    val pending = rows.filter(_._1.status == EvaluationStatus.Unknown)
    def rank(r: Rule) = (priority(r), -r.tendency.ordinal)
    val winner = hits.maxByOption(pair => rank(pair._2)).map(_._2)
    val (best, lower) = hits.partition(pair => winner.exists(r => rank(r) == rank(pair._2)))
    val uncertain = pending.filter { (_, rule) =>
      winner.forall(r => Ordering[(Int,Int)].gteq(rank(rule), rank(r)))
    }
    val tendency = winner.filter(r => uncertain.forall(_._2.tendency == r.tendency)).map(_.tendency)
    ActionPreference(rows.head._1.player, rows.head._1.action, tendency,
      best.map(_._1.rule), lower.map(_._1.rule), uncertain.map(_._1.rule))

  def matches(t: Target, slot: FormationSlot, player: AthleteId): Boolean = t match
    case Target.Everyone => true
    case Target.Players(ids) => ids.toSortedSet.contains(player)
    case Target.Positions(kinds) => kinds.toSortedSet.contains(slot.position)
    case Target.FormationPositions(ids) => ids.toSortedSet.contains(slot.id)

  def laneOf(point: FormationPoint): BallLane =
    val y = point.y * 3
    if y < 100 then BallLane.Left else if y > 200 then BallLane.Right else BallLane.Centre

  def preview(at: ReadAt, board: Board, scene: Scene, athletes: Vector[Athlete],
      ready: TacticReview.Ready): SituationPreview =
    val attrs = athletes.map(a => a.id -> a.attributes).toMap
    val lineup = board.assignments.map(a => a.slotId -> a.athleteId).toMap
    val placed = board.draft.formation.slots.flatMap(s => lineup.get(s.id).map(id => (s, id)))
    val distances = scene.distances.map(d => d.player -> d.metres.value).toMap
    def candidates(t: Target) = placed.filter((s, id) => s.position != Position.Goalkeeper && matches(t,s,id))
    def accepts(filter: CarrierFilter, slot: FormationSlot, id: AthleteId) =
      matches(filter.who, slot, id) && filter.minimums.forall((a, min) => a.read(attrs(id)) >= min.value)
    def evaluate(ref: RuleRef, rule: Rule, slot: FormationSlot, id: AthleteId): RuleEvaluation =
      val failed = Vector.newBuilder[String]
      val missing = Vector.newBuilder[String]
      def check(key: String, tested: Option[Boolean]): Unit = tested match
        case Some(false) => failed += key
        case None => missing += key
        case Some(true) => ()
      def offBall(f: OffBallFilter): Unit =
        f.within.foreach(m => check("distance", distances.get(id).map(_ <= m.value)))
        f.side.foreach { side =>
          val lane = laneOf(slot.point)
          if lane == BallLane.Centre then failed += "side"
          else check("side", scene.ballLane.map(b =>
            b != BallLane.Centre && ((side == RelativeSide.Strong) == (lane == b))))
        }
      rule.score.foreach(s => check("score", scene.score.map(_ == s)))
      rule.instruction match
        case Instruction.Support(_, w) => offBall(w.self)
        case Instruction.Defend(_, w) => offBall(w.self)
        case _ => ()
      (scene.possession, rule.instruction) match
        case (PossessionCase.Unknown, _) => missing += "possession"
        case (PossessionCase.Ours(phase, holder), Instruction.WithBall(_, required)) =>
          required.foreach(p => check("phase", phase.map(_ == p)))
          check("holder", Option.unless(holder == OwnHolder.Unknown)(holder == OwnHolder.Player(id)))
        case (PossessionCase.Ours(phase, holder), Instruction.Support(_, w)) =>
          w.phase.foreach(p => check("phase", phase.map(_ == p)))
          holder match
            case OwnHolder.Unknown => missing += "holder"
            case OwnHolder.InFlight => if w.carrier.nonEmpty then failed += "carrier"
            case OwnHolder.Player(actual) =>
              if actual == id then failed += "holder"
              w.carrier.foreach(f => check("carrier", Some(placed.exists((s,p) => p == actual && accepts(f,s,p)))))
        case (PossessionCase.Theirs(phase, confirmed), Instruction.Defend(_, w)) =>
          check("holder", confirmed)
          w.phase.foreach(p => check("phase", phase.map(_ == p)))
        case _ => failed += "possession"
      val misses = failed.result()
      val unknown = missing.result()
      val status = if misses.nonEmpty then EvaluationStatus.Missed
        else if unknown.nonEmpty then EvaluationStatus.Unknown else EvaluationStatus.Matched
      RuleEvaluation(ref, id, action(rule.instruction), status, if misses.nonEmpty then misses else unknown)

    val gaps = Vector.newBuilder[TargetUse]
    val rows = TacticRules.rules(board.draft.entries).flatMap { (ref, rule) =>
      val people = candidates(rule.target)
      if people.isEmpty then gaps += TargetUse.Executor(ref)
      rule.instruction match
        case Instruction.Support(_, w) => w.carrier.foreach { f =>
          if !placed.exists((s,p) => accepts(f,s,p) && (people.isEmpty || people.exists(_._2 != p))) then
            gaps += TargetUse.Carrier(ref)
        }
        case _ => ()
      people.map((s,id) => evaluate(ref,rule,s,id) -> rule)
    }
    val applicable = rows.filterNot(_._1.status == EvaluationStatus.Missed)
    val preferences = applicable.groupBy(pair => (pair._1.player, pair._1.action))
      .toVector.sortBy((key, _) => (key._1.value,key._2)).map(pair => resolve(pair._2))
    val constraints = ready.directives.runLimits.zip(ready.sources.limits).map { (limit, refs) =>
      val people = candidates(limit.group).map(_._2)
      if people.isEmpty then refs.toVector.foreach(ref => gaps += TargetUse.RunGroup(ref))
      BoardConstraint(limit, refs.toVector, people, limit.maximum.value == 0)
    }
    SituationPreview(at, rows.map(_._1), preferences, constraints, gaps.result())
