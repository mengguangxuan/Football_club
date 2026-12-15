package services.matches.utils

import services.matches.objects.{ControlReading, FullTime, HalfTime, MatchFrame, Timed, TimelineFact}

private[matches] object MatchSequence:
  def readings(playback: Vector[MatchFrame]): Iterator[Timed[ControlReading]] =
    playback.iterator.flatMap { frame =>
      val earlier = frame.intermediate.getOrElse(Vector.empty)
      val end = for
        control <- frame.control
        phase <- frame.phase
      yield Timed(frame.clock, ControlReading(control, phase), frame.engineStep)
      earlier.iterator.zipWithIndex.map { (reading, i) =>
        Timed(frame.clock, reading, frame.engineStep.map(_ - earlier.size + i))
      } ++ end.iterator
    }

  def complete(playback: Vector[MatchFrame]): Boolean =
    playback.headOption.exists(f => f.engineStep.exists(_ <= 0) && f.intermediate.exists(_.isEmpty)) &&
      playback.forall(f => f.control.isDefined && f.phase.isDefined && f.engineStep.isDefined && f.intermediate.isDefined) &&
      playback.zip(playback.drop(1)).forall { (prev, next) =>
        next.engineStep.get - prev.engineStep.get == next.intermediate.get.size + 1
      }

  // An observation follows all contacts in its step. Old recordings only have bucket ends.
  def foreach(events: Vector[Timed[TimelineFact]], playback: Vector[MatchFrame])
             (observe: Timed[ControlReading] => Unit)(record: Timed[TimelineFact] => Unit): Unit =
    val frames = readings(playback).buffered
    events.foreach { event =>
      def before(sample: Timed[ControlReading]): Boolean =
        val time = MatchParticipation.seconds(sample.clock)
        val at = MatchParticipation.seconds(event.clock)
        time < at || (time == at && (event.fact == HalfTime || event.fact == FullTime ||
          sample.engineStep.exists(s => event.engineStep.exists(_ > s))))
      while frames.hasNext && before(frames.head) do
        observe(frames.next())
      record(event)
    }
    frames.foreach(observe)
