package services.matches.utils

import services.athlete.objects.{Athlete, AthleteId, Position, Rating}
import services.matches.objects.*
import services.matches.objects.apiTypes.{Candidates, Shortfall, TargetAssignment, TargetGap}
import services.tactics.objects.*

private[matches] object PlanAssignments:
  def resolve(tactic: Tactic, lineup: Lineup, registered: Vector[Athlete],
      states: Vector[PlayerState]): Vector[TargetAssignment] =
    val attributes = registered.map(p => p.id -> p.attributes).toMap
    val status = states.map(p => p.athleteId -> p.status).toMap
    val assigned = lineup.starters.map(p => p.slotId -> p).toMap
    val starters = lineup.starters.map(_.athleteId).toSet
    val slots = tactic.formation.slots

    def gap(id: AthleteId): TargetGap =
      if !attributes.contains(id) then TargetGap.NotRegistered(id)
      else status.get(id) match
        case Some(LineupStatus.Dismissed) => TargetGap.Dismissed(id)
        case Some(LineupStatus.Withdrawn | LineupStatus.OnField(_)) => TargetGap.Withdrawn(id)
        case _ => TargetGap.Substitute(id)

    def candidates(target: Target, carrier: Boolean = false): Candidates =
      val missing = Vector.newBuilder[TargetGap]
      val selected = target match
        case Target.Everyone => slots
        case Target.FormationPositions(ids) => slots.filter(s => ids.toSortedSet.contains(s.id))
        case Target.Positions(kinds) =>
          kinds.toSortedSet.filterNot(k => slots.exists(_.position == k)).foreach(k => missing += TargetGap.AbsentKind(k))
          slots.filter(s => kinds.toSortedSet.contains(s.position))
        case Target.Players(ids) =>
          ids.toSortedSet.filterNot(starters).foreach(id => missing += gap(id))
          slots.filter(s => assigned.get(s.id).exists(p => ids.toSortedSet.contains(p.athleteId)))
      val eligible = selected.flatMap { slot =>
        assigned.get(slot.id) match
          case None =>
            missing += TargetGap.Vacant(slot.id)
            None
          case Some(p) if !carrier && slot.position == Position.Goalkeeper =>
            if target != Target.Everyone then missing += TargetGap.KeeperExcluded(p.athleteId)
            None
          case player => player
      }
      Candidates(eligible, missing.result())

    def holder(ref: RuleRef, filter: CarrierFilter): TargetAssignment =
      val pool = candidates(filter.who, carrier = true)
      val minima = filter.minimums.toVector.sortBy(_._1.ordinal)
      val shortfalls = pool.eligible.flatMap { assignment =>
        val id = assignment.athleteId
        minima.flatMap { (attr, minimum) =>
          val actual = attr.read(attributes(id))
          Option.when(actual < minimum.value)(Shortfall(id, attr, minimum, Rating.from(actual).toOption.get))
        }
      }
      val excluded = shortfalls.map(_.player).toSet
      TargetAssignment.Carrier(ref, pool.copy(eligible = pool.eligible.filterNot(p => excluded(p.athleteId))), shortfalls)

    tactic.entries.flatMap { entry =>
      val rules = entry.rules.zipWithIndex.flatMap { (rule, index) =>
        val ref = RuleRef(entry.id, index)
        val carrier = rule.instruction match
          case Instruction.Support(_, w) => w.carrier.map(holder(ref, _))
          case _ => None
        Vector(TargetAssignment.Executor(ref, candidates(rule.target))) ++ carrier
      }
      rules ++ entry.runLimits.zipWithIndex.map { (limit, index) =>
        TargetAssignment.RunGroup(LimitRef(entry.id, index), candidates(limit.group))
      }
    }
