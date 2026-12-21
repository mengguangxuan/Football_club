package services.matches.utils

import services.matches.objects.*
import services.matches.objects.apiTypes.{PlayerMovement, RunningSamples}
import services.athlete.objects.{AthleteId, Position}

private[matches] final class MovementAnalysis(detail: DetailedMatch, playback: Vector[MatchFrame], tracked: Boolean):
  private val points = playback.flatMap(_.players).groupMap(_.athleteId)(_.point)
  private val open = MatchSequence.readings(playback).collect {
    case Timed(_, ControlReading(_, PlayPhase.OpenPlay), Some(step)) => step
  }.toSet
  private val defenders = detail.plans.map { plan =>
    val slots = plan.tactic.formation.slots.collect {
      case slot if slot.position == Position.CentreBack || slot.position == Position.FullBack => slot.id
    }.toSet
    plan.lineup.starters.filter(s => slots(s.slotId)).map(_.athleteId).toSet
  }

  def line(home: Boolean): Option[Double] =
    val heights = playback.filter(_.phase.contains(PlayPhase.OpenPlay)).flatMap { frame =>
      defenders.lift(if home then frame.homePlan else frame.awayPlan).flatMap { ids =>
        val xs = frame.players.filter(p => ids(p.athleteId)).map(p => PitchAnalysis.attack(p.point, home).x)
        Option.when(xs.nonEmpty)(xs.sum / xs.size)
      }
    }
    Option.when(heights.nonEmpty)(heights.sum / heights.size)

  def movement(id: AthleteId, home: Boolean): Option[PlayerMovement] = points.get(id).map { samples =>
    val average = PitchPoint(samples.map(_.x).sum / samples.size, samples.map(_.y).sum / samples.size)
    val runs = Option.when(tracked && detail.simulation.contains(MatchSimulation.Grf) &&
      playback.forall(f => !f.players.exists(_.athleteId == id) || f.motion.exists(_.exists(_.athleteId == id)))) {
      running(id)
    }
    val carries = Option.when(tracked)(progressiveCarries(id, home))
    PlayerMovement(average, samples.size, runs, carries)
  }

  private def progressiveCarries(id: AthleteId, home: Boolean): Int =
    var origin = Option.empty[Double]
    var counted = false
    var count = 0
    playback.foreach { f =>
      def owned(r: ControlReading): Boolean = r.phase == PlayPhase.OpenPlay && r.control.controller.contains(id)
      if !f.intermediate.exists(_.forall(owned)) || MatchParticipation.seconds(f.clock) == 2700 then origin = None
      if MatchParticipation.seconds(f.clock) == 2700 || !f.phase.contains(PlayPhase.OpenPlay) || !f.control.exists(_.controller.contains(id)) then origin = None
      else
        val x = PitchAnalysis.attack(f.ball.position, home).x
        if origin.isEmpty then
          origin = Some(x)
          counted = false
        else if !counted && (x - origin.get) * 1.088 >= 10 then
          counted = true
          count += 1
    }
    count

  // Default GRF uses 10 physics ticks per observation. The game clock is compressed.
  private def running(id: AthleteId): RunningSamples =
    var metres = 0.0
    var high = 0
    var first = 0
    var second = 0
    var acc = 0
    var dec = 0
    var previousAcceleration = 0.0
    var previous = Option.empty[(Int, PitchPoint, Double)]
    playback.foreach { frame =>
      val sample = for
        step <- frame.engineStep if open(step)
        player <- frame.players.find(_.athleteId == id)
        motion <- frame.motion.flatMap(_.find(_.athleteId == id))
      yield (step, player.point, PitchAnalysis.metres(motion.displacement.dx, motion.displacement.dy) * 10)
      val segment = for
        (start, a, before) <- previous
        (end, b, speed) <- sample
        if end > start && (start to end).forall(open)
        distance = PitchAnalysis.metres(b.x - a.x, b.y - a.y)
        if distance <= (end - start) * 1.5
      yield
        metres += distance
        if before < 5.5 && speed >= 5.5 then high += 1
        if before < 7 && speed >= 7 then
          if MatchParticipation.seconds(frame.clock) <= 2700 then first += 1 else second += 1
        val acceleration = (speed - before) * 10 / (end - start)
        if previousAcceleration < 3 && acceleration >= 3 then acc += 1
        if previousAcceleration > -3 && acceleration <= -3 then dec += 1
        acceleration
      previousAcceleration = segment.getOrElse(0.0)
      previous = if MatchParticipation.seconds(frame.clock) == 2700 then None else sample
    }
    RunningSamples(metres, high, first, second, acc, dec)
