package services.matches.utils

import services.matches.objects.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

private[matches] object Possessions:
  // Half-open intervals of observed team possession. Loose balls do not start a new spell.
  def periods(events: Vector[Timed[TimelineFact]], frames: Vector[MatchFrame],
              teams: Map[AthleteId, TeamId]): Vector[TeamPossession] =
    if !MatchSequence.complete(frames) then return Vector.empty
    val stops = events.collect {
      case Timed(_, _: Goal | _: Foul | _: RestartTaken, Some(step)) => step
    }.toSet
    val periods = Vector.newBuilder[TeamPossession]
    var active = Option.empty[TeamPossession]
    def close(step: Int): Unit =
      active.filter(_.startStep < step).foreach(p => periods += p.copy(endStep = step))
      active = None

    val halfTime = frames.find(f => MatchParticipation.seconds(f.clock) == 45 * 60).flatMap(_.engineStep)
    MatchSequence.readings(frames).foreach { reading =>
      val step = reading.engineStep.get
      if step < 0 || halfTime.contains(step) || stops(step) || reading.fact.phase != PlayPhase.OpenPlay then close(step)
      else reading.fact.control.controller.foreach { by =>
        teams.get(by) match
          case None => close(step)
          case Some(team) => active match
            case Some(p) if p.teamId == team => active = Some(p.copy(lastController = by))
            case _ =>
              close(step)
              active = Some(TeamPossession(team, step, step, by, by))
      }
    }
    frames.lastOption.flatMap(_.engineStep).foreach(close)
    periods.result()

  def changes(periods: Vector[TeamPossession], passes: Vector[PassOutcome],
              events: Vector[Timed[TimelineFact]]): Vector[Turnover] =
    val losses = passes.collect {
      case PassOutcome(pass, Some(Timed(_, PassEnd.OpponentControl(by), Some(step)))) => (step, by) -> pass
    }.groupMap(_._1)(_._2)
    val touches = events.collect {
      case Timed(clock, t: Touch, Some(step)) if t.kind == TouchKind.IntentionalKick ||
          t.kind == TouchKind.IntentionalNonKick => Timed(clock, t, Some(step))
    }
    periods.zip(periods.drop(1)).collect {
      case (before, after) if before.endStep == after.startStep && before.teamId != after.teamId =>
        val pass = losses.get((after.startStep, after.firstController)).collect {
          case Vector(single) => single
        }.filter { p =>
          p.fact.touch.by == before.lastController && p.engineStep.exists(s => s >= before.startStep && s < before.endStep)
        }
        val interception = pass.flatMap { p =>
          touches.findLast(t => t.fact.by == after.firstController &&
            t.engineStep.exists(s => p.engineStep.exists(_ < s) && s <= after.startStep))
        }
        Turnover(before, after, pass, interception)
    }
