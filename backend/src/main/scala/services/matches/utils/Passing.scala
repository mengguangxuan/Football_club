package services.matches.utils

import services.matches.objects.*
import services.matches.objects.apiTypes.{PassConnection, PlayerPassing}
import services.squad.objects.{AthleteId, TeamId}

private[matches] object Passing:
  def outcomes(events: Vector[Timed[TimelineFact]], playback: Vector[MatchFrame],
               teams: Map[AthleteId, TeamId]): Vector[PassOutcome] =
    val results = Vector.newBuilder[PassOutcome]
    var pending = Option.empty[Timed[Pass]]
    var possibleReceiver = Option.empty[AthleteId]

    def finish(end: Option[Timed[PassEnd]]): Unit =
      pending.foreach(pass => results += PassOutcome(pass, end))
      pending = None
      possibleReceiver = None

    def control(by: AthleteId, clock: MatchClock, step: Option[Int]): Unit =
      pending.foreach { pass =>
        val passer = pass.fact.touch.by
        val end = for
          from <- teams.get(passer)
          to <- teams.get(by)
          if possibleReceiver.forall(_ == by)
        yield
          if by == passer then PassEnd.ReturnedToPasser
          else if from == to then PassEnd.ReceivedBy(by)
          else PassEnd.OpponentControl(by)
        finish(end.map(Timed(clock, _, step)))
      }

    def observedControl(by: AthleteId, clock: MatchClock, step: Option[Int]): Unit =
      // An ownership sample at release can still name the passer.
      val atRelease = pending.exists(p => p.fact.touch.by == by && p.engineStep.exists(step.contains))
      if !atRelease then control(by, clock, step)

    def restart(kind: RestartKind, clock: MatchClock, step: Option[Int]): Unit =
      val end = kind match
        case RestartKind.Corner | RestartKind.ThrowIn | RestartKind.GoalKick => PassEnd.OutOfPlay(kind)
        case _ => PassEnd.Interrupted
      finish(Some(Timed(clock, end, step)))

    val deadBalls = playback.collect {
      case frame if frame.phase.exists(_ != PlayPhase.OpenPlay) => MatchParticipation.seconds(frame.clock)
    }.toSet
    MatchSequence.foreach(events, playback) { frame =>
      frame.phase match
        case Some(PlayPhase.OpenPlay) =>
          frame.control.flatMap(_.controller).foreach(by => observedControl(by, frame.clock, frame.engineStep))
        case Some(PlayPhase.Preparing(kind)) => restart(kind, frame.clock, frame.engineStep)
        case Some(PlayPhase.Stopped) => finish(Some(Timed(frame.clock, PassEnd.Interrupted, frame.engineStep)))
        case None => finish(None)
    } { event =>
      def play(touch: Touch): Unit =
        if intentional(touch) then control(touch.by, event.clock, event.engineStep)
        else finish(None)

      event.fact match
        case p: Pass =>
          // A one-touch pass closes the previous attempt before opening its own.
          play(p.touch)
          if intentional(p.touch) then pending = Some(Timed(event.clock, p, event.engineStep))
        case Shot(touch, _) => play(touch)
        case touch: Touch if pending.isDefined && intentional(touch) =>
          // A touch can be a block. Wait for control or a deliberate next play.
          if possibleReceiver.exists(_ != touch.by) then finish(None)
          else possibleReceiver = Some(touch.by)
        case touch: Touch if touch.kind == TouchKind.Unverified => finish(None)
        case _: Touch | _: AdvantagePlayed | _: CardShown => ()
        case Recovery(_, by) =>
          if !deadBalls.contains(MatchParticipation.seconds(event.clock)) then observedControl(by, event.clock, event.engineStep)
        case RestartTaken(kind, _, _, _) => restart(kind, event.clock, event.engineStep)
        case _: Foul | _: Goal | HalfTime | FullTime =>
          finish(Some(Timed(event.clock, PassEnd.Interrupted, event.engineStep)))
        case _ => finish(None)
    }
    finish(None)
    results.result()

  private def intentional(touch: Touch): Boolean =
    touch.kind == TouchKind.IntentionalKick || touch.kind == TouchKind.IntentionalNonKick

  def summary(outcomes: Vector[PassOutcome]): PlayerPassing =
    val ends = outcomes.flatMap(_.end.map(_.fact))
    val receivers = ends.collect { case PassEnd.ReceivedBy(id) => id }
    val connections = receivers.groupMapReduce(identity)(_ => 1)(_ + _).toVector
      .map((id, count) => PassConnection(id, count)).sortBy(c => (-c.count, c.receiver.value))
    PlayerPassing(outcomes.size, receivers.size, ends.count(_.isInstanceOf[PassEnd.OpponentControl]),
      ends.count(_.isInstanceOf[PassEnd.OutOfPlay]), ends.count(_ == PassEnd.ReturnedToPasser),
      outcomes.size - ends.size + ends.count(_ == PassEnd.Interrupted), connections)
