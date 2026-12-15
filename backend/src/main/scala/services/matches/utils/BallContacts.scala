package services.matches.utils

import services.matches.objects.{BallContact, Clearance, Pass, Shot, Timed, TimelineFact, Touch, TouchKind}

private[matches] object BallContacts:
  def shots(events: Vector[Timed[TimelineFact]]): Vector[Timed[Shot]] =
    events.collect { case Timed(clock, shot: Shot, step) => Timed(clock, shot, step) }

  def verified(events: Vector[Timed[TimelineFact]]): Vector[Timed[Touch]] =
    events.collect { case Timed(clock, contact: BallContact, step) =>
      Timed(clock, touchOf(contact), step)
    }.filterNot(_.fact.kind == TouchKind.Unverified)

  private def touchOf(contact: BallContact): Touch = contact match
    case touch: Touch => touch
    case Pass(touch, _, _) => touch
    case Shot(touch, _) => touch
    case Clearance(touch) => touch
