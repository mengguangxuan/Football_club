package services.matches.utils

import services.matches.objects.{MatchFrame, Timed, TimelineFact}

private[matches] object MatchSequence:
  // Samples describe the end of the bucket. Preserve every occurrence in source order.
  def foreach(events: Vector[Timed[TimelineFact]], playback: Vector[MatchFrame])
             (observe: MatchFrame => Unit)(record: Timed[TimelineFact] => Unit): Unit =
    val frames = playback.iterator.buffered
    events.foreach { event =>
      while frames.hasNext && MatchParticipation.seconds(frames.head.clock) < MatchParticipation.seconds(event.clock) do
        observe(frames.next())
      record(event)
    }
    frames.foreach(observe)
