package services.football.utils

import scala.util.Random
import services.football.objects.*

private[football] object MatchEngine:
  private[football] def advance(state: WorldState, fixture: Match, detail: DetailedMatch): DetailedMatch =
    val homeIndex = detail.plans.lastIndexWhere(_.teamId == fixture.home)
    val awayIndex = detail.plans.lastIndexWhere(_.teamId == fixture.away)
    val home = detail.plans(homeIndex)
    val away = detail.plans(awayIndex)
    val random = new Random(state.seed ^ fixture.id.value.hashCode.toLong ^ (detail.clock.minute.toLong << 32))
    val player = detail.participants.map(a => a.id -> a).toMap
    val minute = (detail.clock.minute + 15).min(90)
    val start = MatchClock(minute - 2, 0)
    val move = MatchClock(minute - 1, 0)
    val end = MatchClock(minute, 0)
    val homeAttack = random.nextDouble() < 0.5
    val attack = if homeAttack then home else away
    val defence = if homeAttack then away else home

    def positionOf(plan: MatchPlan, assignment: LineupAssignment): FormationSlot =
      plan.tactic.formation.slots.find(_.id == assignment.slotId).get
    def dutyOf(plan: MatchPlan, assignment: LineupAssignment): Duty =
      plan.tactic.positions.find(_.slotId == assignment.slotId).map(_.duty).getOrElse(Duty.Support)
    def skill(plan: MatchPlan, assignment: LineupAssignment, rating: AthleteAttributes => Int): Double =
      val athlete = player(assignment.athleteId)
      val position = positionOf(plan, assignment).position
      val familiarity = athlete.profile.positions.find(_.position == position).map(_.proficiency).getOrElse(35)
      val practiced = state.training.exists { session =>
        session.teamId == plan.teamId && (session.state match
          case TrainingState.Completed(effects) => effects.exists(_.athleteId == athlete.id)
          case _ => false) && (session.content match
          case TrainingContent.Tactical(_, id, version, slots) =>
            id == plan.tactic.id && version == plan.tactic.version && slots.contains(assignment.slotId)
          case _ => false)
      }
      rating(athlete.attributes) * (0.55 + athlete.condition.fitness * 0.004 - minute * 0.001) +
        familiarity * 0.12 + (if practiced then 4 else 0)

    val outfield = attack.lineup.starters.filter(a => positionOf(attack, a).position != Position.Goalkeeper)
    val passer = outfield.maxBy(a => skill(attack, a, _.passing))
    val candidates = outfield.filterNot(_ == passer)
    val receiver = candidates.maxBy { a =>
      val slot = positionOf(attack, a)
      val duty = dutyOf(attack, a)
      val styleBonus = attack.tactic.instructions.buildUp match
        case BuildUp.Wide => math.abs(slot.inPossession.y - 50) * 0.55 + (if duty == Duty.Overlap then 14 else 0)
        case BuildUp.Direct => slot.inPossession.x * 0.25 + (if duty == Duty.RunBehind then 13 else 0)
        case BuildUp.Short => 17 - math.hypot(slot.inPossession.x - positionOf(attack, passer).inPossession.x,
          slot.inPossession.y - positionOf(attack, passer).inPossession.y) * 0.3
      val transitionBonus = if attack.tactic.instructions.transition == TransitionStyle.Counter && duty == Duty.RunBehind then 8 else 0
      skill(attack, a, _.finishing) + styleBonus + transitionBonus
    }
    val receiverTarget = positionOf(attack, receiver).inPossession
    val defendingOutfield = defence.lineup.starters.filter(a => positionOf(defence, a).position != Position.Goalkeeper)
    val marker = defendingOutfield.minBy { a =>
      val raw = positionOf(defence, a).outOfPossession
      val distance = math.hypot((100 - raw.x) - receiverTarget.x, (100 - raw.y) - receiverTarget.y)
      distance - (if dutyOf(defence, a) == Duty.Cover then 12 else 0)
    }
    val keeper = defence.lineup.starters.find(a => positionOf(defence, a).position == Position.Goalkeeper).get
    val defensiveShape = defence.tactic.instructions.defence match
      case Defence.HighPress => 7.0
      case Defence.MidBlock => 3.0
      case Defence.LowBlock => 0.0
    val progress = probability(0.57 + (skill(attack, passer, _.passing) - skill(defence, marker, _.tackling) - defensiveShape) / 180)
    val shot = random.nextDouble() < progress
    val separation = math.abs(receiverTarget.y - 50)
    val finishing = probability(0.25 + (skill(attack, receiver, _.finishing) - skill(defence, keeper, _.goalkeeping)) / 210 - separation / 400)
    val goal = shot && random.nextDouble() < finishing

    def point(plan: MatchPlan, assignment: LineupAssignment): PitchPoint =
      val slot = positionOf(plan, assignment)
      val local = if plan.teamId == attack.teamId then slot.inPossession else slot.outOfPossession
      if plan.teamId == fixture.home then local else PitchPoint(100 - local.x, 100 - local.y)
    def frame(clock: MatchClock, carrier: LineupAssignment, carrierPlan: MatchPlan): MatchFrame =
      val positions = Vector(home, away).flatMap(p => p.lineup.starters.map(a => PlayerPosition(a.athleteId, point(p, a))))
      MatchFrame(clock, homeIndex, awayIndex, point(carrierPlan, carrier), positions)

    val events = Vector.newBuilder[MatchEvent]
    val frames = Vector.newBuilder[MatchFrame]
    frames += frame(start, passer, attack)
    if shot then
      events += MatchEvent(move, MatchAction.Progression(attack.teamId, passer.athleteId, receiver.athleteId))
      frames += frame(move, receiver, attack)
      events += MatchEvent(end, MatchAction.Shot(attack.teamId, receiver.athleteId))
      if goal then events += MatchEvent(end.copy(sequence = 1), MatchAction.Goal(attack.teamId, receiver.athleteId))
    else
      events += MatchEvent(move, MatchAction.Recovery(defence.teamId, marker.athleteId))
      frames += frame(move, marker, defence)
    val clock = end.copy(sequence = 2)
    if minute == 90 then events += MatchEvent(clock, MatchAction.FullTime)
    val score =
      if !goal then detail.score
      else if homeAttack then detail.score.copy(homeGoals = detail.score.homeGoals + 1)
      else detail.score.copy(awayGoals = detail.score.awayGoals + 1)
    detail.copy(clock = clock, score = score, events = detail.events ++ events.result(), frames = detail.frames ++ frames.result())

  private def probability(value: Double): Double = value.max(0.05).min(0.92)
