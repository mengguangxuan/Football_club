package services.matches.utils

import services.matches.objects.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

private[matches] object DirectScoring:
  // A first-time shot is itself evidence of who received the pass. A target is not.
  def counts(events: Vector[Timed[TimelineFact]], playback: Vector[MatchFrame],
             teams: Map[AthleteId, TeamId]): (Map[AthleteId, Int], Map[AthleteId, Int]) =
    val keys = scala.collection.mutable.Map.empty[AthleteId, Int].withDefaultValue(0)
    val assists = scala.collection.mutable.Map.empty[AthleteId, Int].withDefaultValue(0)
    var pass = Option.empty[Timed[Pass]]
    var receiver = Option.empty[AthleteId]
    // Keep the creating pass on this particular shot occurrence, even for identical shots.
    var pending = Option.empty[(AthleteId, AthleteId)] // shooter, passer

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
          receive(s.touch.by)
          val creator = pass.map(_.fact.touch.by)
          reset()
          if intentional(s.touch) then creator.foreach { passer =>
            keys(passer) += 1
            pending = Some((s.touch.by, passer))
          }
        case Goal(team, Some(GoalCredit.ScoredBy(scorer))) =>
          pending.foreach { (shooter, passer) =>
            if shooter == scorer && teams.get(scorer).contains(team) then assists(passer) += 1
          }
          reset()
        case _: AdvantagePlayed | _: CardShown => ()
        // Deflections, possession changes, restarts and unverified contacts break direct play.
        case _ => reset()
    }
    (keys.toMap, assists.toMap)
