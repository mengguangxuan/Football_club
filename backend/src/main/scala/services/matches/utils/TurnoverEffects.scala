package services.matches.utils

import services.matches.objects.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

private[matches] object TurnoverEffects:
  def derive(changes: Vector[Turnover], events: Vector[Timed[TimelineFact]], teams: Map[AthleteId, TeamId],
      locate: (Int, AthleteId) => Option[PitchPoint],
      playback: Vector[MatchFrame] = Vector.empty): Vector[TurnoverImpact] =
    val control = MatchSequence.readings(playback).flatMap(r => r.engineStep.map(_ -> r.fact.control.controller)).toMap
    val samples = playback.flatMap(f => f.engineStep.map(_ -> f.ball.position))
    def carry(change: Turnover): Option[Boolean] =
      val previous = change.before
      val end = previous.endStep
      val by = previous.lastController
      val consecutive = (end - 1 to previous.startStep by -1).takeWhile(s => control.get(s).flatten.contains(by))
      val points = consecutive.lastOption.toVector.flatMap(start =>
        samples.collect { case (step, p) if step >= start && step < end => p })
      val released = events.exists(e => e.engineStep.exists(s => s >= end - 1 && s <= end) && (e.fact match
        case p: Pass => p.touch.by == by
        case s: Shot => s.touch.by == by
        case _ => false))
      Option.when(points.size >= 2 && !released && change.lostPass.isEmpty) {
        PitchAnalysis.metres(points.last.x - points.head.x, points.last.y - points.head.y) >= 3
      }

    val shots = BallContacts.shots(events)
    val goals = events.collect { case Timed(clock, goal: Goal, step) => Timed(clock, goal, step) }
    changes.map { change =>
      val next = change.after
      // A goal closes possession at its own step. A shot at the instant the opponent
      // takes control belongs to the outgoing spell, before the control observation.
      def during(step: Int): Boolean = step > next.startStep && step <= next.endStep
      val attempts = shots.filter(s => s.engineStep.exists(during) && teams.get(s.fact.touch.by).contains(next.teamId))
      val goal = goals.find(g => g.engineStep.exists(during) && g.fact.teamId == next.teamId)
      TurnoverImpact(change, carry(change), locate(next.startStep, next.firstController), attempts, goal)
    }
