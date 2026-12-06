package services.football.utils

import scala.util.Random
import services.football.objects.*
import services.football.utils.TacticalMovement.*

private[football] object MatchEngine:
  private final case class PassOption(receiver: LineupAssignment, target: PitchPoint, score: Double, bias: Int, rival: Boolean)

  private[football] def advance(state: CareerState, fixture: Match, detail: DetailedMatch): (DetailedMatch, Vector[AthleteAction]) =
    val homeIndex = detail.plans.lastIndexWhere(_.teamId == fixture.home)
    val awayIndex = detail.plans.lastIndexWhere(_.teamId == fixture.away)
    val home = detail.plans(homeIndex)
    val away = detail.plans(awayIndex)
    val random = new Random(state.seed ^ fixture.id.value.hashCode.toLong ^ (detail.clock.minute.toLong << 32))
    val players = detail.participants.map(p => p.id -> p).toMap
    val minute = (detail.clock.minute + 15).min(90)
    val events = Vector.newBuilder[MatchEvent]
    val frames = Vector.newBuilder[MatchFrame]
    val actions = Vector.newBuilder[AthleteAction]
    var score = detail.score

    def slot(plan: MatchPlan, assignment: LineupAssignment): FormationSlot =
      plan.tactic.formation.slots.find(_.id == assignment.slotId).get

    def role(plan: MatchPlan, assignment: LineupAssignment): PositionInstruction =
      plan.tactic.positions.find(_.slotId == assignment.slotId).getOrElse(
        PositionInstruction(assignment.slotId, InPossessionRole.OfferSupport, OutOfPossessionRole.MaintainShape))

    def outfield(plan: MatchPlan): Vector[LineupAssignment] =
      plan.lineup.starters.filter(a => slot(plan, a).position != Position.Goalkeeper)

    def skill(plan: MatchPlan, assignment: LineupAssignment, rating: AthleteAttributes => Int): Double =
      val athlete = players(assignment.athleteId)
      val position = slot(plan, assignment).position
      val familiarity = athlete.profile.positions.find(_.position == position).map(_.proficiency).getOrElse(35)
      val practiced = state.training.exists { session =>
        session.teamId == plan.teamId && (session.state match
          case TrainingState.Completed(effects) => effects.exists(e => e.athleteId == athlete.id && !e.leftEarly.contains(true))
          case _ => false) && (session.content match
          case TrainingContent.Tactical(_, id, version, slots) =>
            id == plan.tactic.id && version == plan.tactic.version && slots.contains(assignment.slotId)
          case _ => false)
      }
      rating(athlete.attributes) * (0.55 + athlete.condition.fitness * 0.004 - minute * 0.001) +
        familiarity * 0.12 + (if practiced then 4 else 0)

    def recordFrame(clock: MatchClock, attack: MatchPlan, positions: Vector[PlayerPosition], ball: PitchPoint): Unit =
      def toHome(point: PitchPoint): PitchPoint =
        if attack.teamId == fixture.home then point else turn(point)
      frames += MatchFrame(clock, homeIndex, awayIndex, toHome(ball),
        positions.map(p => p.copy(point = toHome(p.point))))

    // Positions are expressed in the attacking team's orientation during each exchange.
    def exchange(
      attack: MatchPlan, defence: MatchPlan, start: MatchClock, duelMinute: Int,
      recovered: Option[(LineupAssignment, PitchPoint)]
    ): Option[(LineupAssignment, PitchPoint)] =
      val attackInstructions = attack.tactic.instructions
      val defenceInstructions = defence.tactic.instructions
      val passer = recovered.map(_._1).getOrElse(outfield(attack).maxBy(a => skill(attack, a, _.passing)))
      val from = recovered.map(_._2).getOrElse(slot(attack, passer).inPossession)
      val regroup = recovered.nonEmpty && defenceInstructions.transition.onLoss == OnLoss.Regroup
      val attackingBase = attack.lineup.starters.map { a =>
        val base = if a == passer then from else slot(attack, a).inPossession
        PlayerPosition(a.athleteId, base)
      }
      val defendingBase = defence.lineup.starters.map { a =>
        val base = slot(defence, a).outOfPossession
        val shifted = if slot(defence, a).position == Position.Goalkeeper then base
          else defensive(base, defenceInstructions.outOfPossession.block, regroup)
        PlayerPosition(a.athleteId, turn(shifted))
      }
      recordFrame(start, attack, attackingBase ++ defendingBase, from)

      val targets = outfield(attack).filterNot(_ == passer).map { a =>
        a -> attacking(slot(attack, a).inPossession, role(attack, a).inPossession, from)
      }
      val possession = attackInstructions.inPossession
      val options = targets.map { case (a, target) =>
        val onRegain = recovered.fold(0.0) { _ =>
          attackInstructions.transition.onRegain match
            case OnRegain.Counter => (target.x - from.x) * 0.38
            case OnRegain.Retain => -distance(from, target) * 0.28
        }
        val tacticalScore = skill(attack, a, _.finishing) * 0.33 + passPreference(possession.passing, from, target) +
          focusPreference(possession.focus, target) + onRegain
        val person = RelationshipPerson.Player(a.athleteId)
        val ties = state.relationships.filter(r => r.teamId == attack.teamId &&
          r.from == RelationshipPerson.Player(passer.athleteId) && r.to == person)
        val rival = ties.exists(_.kind match
          case RelationshipKind.Rivalry(focus) => focus.contains(RivalryFocus.Possession)
          case _ => false
        )
        val bias = (if ties.exists(_.kind == RelationshipKind.Following) then 2 else 0) - (if rival then 5 else 0)
        PassOption(a, target, tacticalScore, bias, rival)
      }
      val best = options.maxBy(_.score)
      val selected = options.filter(_.score >= best.score - 5).maxBy(o => o.score + o.bias)
      val receiver = selected.receiver
      val target = selected.target
      if best.rival && receiver != best.receiver then
        val teammate = best.receiver.athleteId
        actions += AthleteAction(passer.athleteId, attack.teamId, state.at,
          AthleteActionKind.AvoidPassingTo(fixture.id, MatchClock(duelMinute, 1), teammate, receiver.athleteId),
          Some(RelationshipPerson.Player(teammate)))

      val counterPress = recovered.nonEmpty && defenceInstructions.transition.onLoss == OnLoss.CounterPress
      val press = counterPress || (!regroup && shouldPress(defenceInstructions.outOfPossession.pressing, target))
      val defenders = outfield(defence).map(a => a -> defendingBase.find(_.athleteId == a.athleteId).get.point)
      val pressingTarget = if counterPress then from else target
      val presser =
        if !press then None
        else
          val best = defenders.minBy { case (a, current) =>
            distance(current, pressingTarget) - (if role(defence, a).outOfPossession == OutOfPossessionRole.Press then 8 else 0)
          }
          Option.when(distance(best._2, pressingTarget) <= 30)(best._1)
      val retreated = defenders.map { case (a, base) =>
        val moved =
          if presser.contains(a) then approach(base, pressingTarget, 17)
          else if role(defence, a).outOfPossession == OutOfPossessionRole.Cover then
            approach(base, point(target.x + 9, target.y), 9)
          else base
        a -> moved
      }
      val (marker, markerPoint) = retreated.minBy { case (_, current) => distance(current, target) }
      val keeper = defence.lineup.starters.find(a => slot(defence, a).position == Position.Goalkeeper).get
      val duelClock = MatchClock(duelMinute, 1)
      presser.foreach { a =>
        val pressed = if counterPress then passer else receiver
        events += MatchEvent(MatchClock(duelMinute, 0), MatchAction.Pressure(defence.teamId, a.athleteId, pressed.athleteId))
      }
      val attackingPositions = attackingBase.map(p => p.copy(point = targets.find(_._1.athleteId == p.athleteId).fold(p.point)(_._2)))
      val defendingPositions = defendingBase.map(p => p.copy(point = retreated.find(_._1.athleteId == p.athleteId).fold(p.point)(_._2)))
      val positions = attackingPositions ++ defendingPositions
      val pressure = presser.map { a =>
        val contact = retreated.find(_._1 == a).get._2
        (12 - distance(contact, pressingTarget)).max(0) / 65
      }.getOrElse(0.0)
      val distanceCost = distance(from, target) / 240
      val marking = ((20 - distance(markerPoint, target)).max(0) - 10) / 90
      val chance = probability(0.73 + (skill(attack, passer, _.passing) - skill(defence, marker, _.tackling)) / 210 -
        distanceCost - marking - pressure)
      if random.nextDouble() < chance then
        events += MatchEvent(duelClock, MatchAction.Progression(attack.teamId, passer.athleteId, receiver.athleteId))
        recordFrame(duelClock, attack, positions, target)
        events += MatchEvent(duelClock.copy(sequence = 2), MatchAction.Shot(attack.teamId, receiver.athleteId))
        val finishing = probability(0.25 + (skill(attack, receiver, _.finishing) - skill(defence, keeper, _.goalkeeping)) / 210 +
          (target.x - 75) / 225 - math.abs(target.y - 50) / 400)
        if random.nextDouble() < finishing then
          events += MatchEvent(duelClock.copy(sequence = 3), MatchAction.Goal(attack.teamId, receiver.athleteId))
          score = if attack.teamId == fixture.home then score.copy(homeGoals = score.homeGoals + 1)
            else score.copy(awayGoals = score.awayGoals + 1)
        None
      else
        events += MatchEvent(duelClock, MatchAction.Recovery(defence.teamId, marker.athleteId))
        recordFrame(duelClock, attack, positions, markerPoint)
        Some(marker -> turn(markerPoint))

    val (attack, defence) = if random.nextBoolean() then home -> away else away -> home
    val recovery = exchange(attack, defence, MatchClock(minute - 2, 0), minute - 1, None)
    recovery.foreach { recovered =>
      exchange(defence, attack, MatchClock(minute - 1, 4), minute, Some(recovered))
    }
    val clock = MatchClock(minute, 4)
    if minute == 90 then events += MatchEvent(clock, MatchAction.FullTime)
    detail.copy(clock = clock, score = score, events = detail.events ++ events.result(), frames = detail.frames ++ frames.result()) -> actions.result()

  private def probability(value: Double): Double = value.max(0.05).min(0.92)
