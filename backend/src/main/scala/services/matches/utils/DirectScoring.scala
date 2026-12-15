package services.matches.utils

import services.matches.objects.*
import services.squad.objects.{AthleteId, TeamId}

private[matches] object DirectScoring:
  // A first-time shot is itself evidence of who received the pass. A target is not.
  def derive(events: Vector[Timed[TimelineFact]], playback: Vector[MatchFrame],
             teams: Map[AthleteId, TeamId]): ScoringRelations =
    val keys = Vector.newBuilder[KeyPass]
    val scores = Vector.newBuilder[ScoringShot]
    val assists = Vector.newBuilder[Assist]
    var pass = Option.empty[Timed[Pass]]
    var receiver = Option.empty[AthleteId]
    // Keep the creating pass on this particular shot occurrence, even for identical shots.
    var pending = Option.empty[(Timed[Shot], Option[KeyPass])]

    def reset(): Unit =
      pass = None
      receiver = None
      pending = None

    def receive(by: AthleteId): Unit =
      pending = None
      pass.foreach { source =>
        val passer = source.fact.touch.by
        if passer != by && teams.get(passer).exists(team => teams.get(by).contains(team)) &&
            receiver.forall(_ == by) then receiver = Some(by)
        else reset()
      }

    def intentional(touch: Touch): Boolean = touch.kind match
      case TouchKind.IntentionalKick | TouchKind.IntentionalNonKick => true
      case _ => false

    MatchSequence.foreach(events, playback) { frame =>
      if frame.fact.phase != PlayPhase.OpenPlay then reset()
      else frame.fact.control.controller.foreach { by =>
        val release = pass.exists(p => p.fact.touch.by == by && p.engineStep.exists(frame.engineStep.contains))
        if !release then receive(by)
      }
    } { event =>
      event.fact match
        case p: Pass =>
          reset()
          if intentional(p.touch) then pass = Some(Timed(event.clock, p, event.engineStep))
        case touch: Touch if intentional(touch) => receive(touch.by)
        case s: Shot =>
          val shot = Timed(event.clock, s, event.engineStep)
          receive(s.touch.by)
          val key = pass.map(KeyPass(_, shot))
          reset()
          if intentional(s.touch) then
            key.foreach(keys += _)
            pending = Some((shot, key))
        case goal @ Goal(team, Some(GoalCredit.ScoredBy(scorer))) =>
          pending.foreach { (shot, key) =>
            if shot.fact.touch.by == scorer && teams.get(scorer).contains(team) then
              val score = ScoringShot(shot, Timed(event.clock, goal, event.engineStep))
              scores += score
              key.foreach(k => assists += Assist(k.pass, score.goal))
          }
          reset()
        case _: AdvantagePlayed | _: CardShown => ()
        // Deflections, possession changes, restarts and unverified contacts break direct play.
        case _ => reset()
    }
    ScoringRelations(keys.result(), scores.result(), assists.result())
