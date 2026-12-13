package services.matches.utils

import services.matches.objects.{Clearance, Pass, Shot, Timed, TimelineFact, Touch, TouchKind}

private[matches] object BallContacts:
  def shots(events: Vector[Timed[TimelineFact]]): Vector[Timed[Shot]] =
    events.collect { case Timed(clock, shot: Shot, step) => Timed(clock, shot, step) }

  def verified(events: Vector[Timed[TimelineFact]]): Vector[Timed[Touch]] =
    events.flatMap { event =>
      val contact = event.fact match
        case touch: Touch => Some(touch)
        case Pass(touch, _, _) => Some(touch)
        case Shot(touch, _) => Some(touch)
        case Clearance(touch) => Some(touch)
        case _ => None
      contact.filterNot(_.kind == TouchKind.Unverified).map(touch => Timed(event.clock, touch, event.engineStep))
    }
