package services.matches.utils.grf.protocol

import io.circe.Decoder

private[matches] enum EventKind:
  case In, Out, Goal, OwnGoal, Shot, Foul, Yellow, Red, Offside, CornerAwarded, HalfTime, FullTime

private[matches] object EventKind:
  given Decoder[EventKind] = Decoder.decodeString.emap(name =>
    values.find(_.toString == name).toRight("Unknown GRF event " + name))

private[matches] final case class GrfEvent(kind: EventKind, side: Int, actor: Int, other: Int, ms: Int,
    tick: Int, sequence: Int):
  def boundary: Boolean = kind == EventKind.HalfTime || kind == EventKind.FullTime
  def goal: Boolean = kind == EventKind.Goal || kind == EventKind.OwnGoal

private[matches] object GrfEvent:
  given Decoder[GrfEvent] = Decoder[(EventKind, Int, Int, Int, Int, Int, Int)].map(GrfEvent.apply.tupled)
