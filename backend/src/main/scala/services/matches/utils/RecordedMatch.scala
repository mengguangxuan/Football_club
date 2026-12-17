package services.matches.utils

import cats.effect.IO
import services.matches.objects.*

/** Immutable inputs and demand-driven indexes. One instance per query, never shared across saves. */
private[matches] final class RecordedMatch(val fixture: Match, val detail: DetailedMatch, val playback: Vector[MatchFrame],
    val appearances: IO[Vector[Player]]):
  val sides = Vector(fixture.home, fixture.away)
  val teams = detail.plans.flatMap(plan => plan.lineup.starters.map(_.athleteId -> plan.teamId)).toMap
  val completePlayback = playback.iterator.map(frame => MatchParticipation.seconds(frame.clock))
    .sameElements((0 to MatchParticipation.seconds(detail.clock) by 5).iterator)
  val reliable = completePlayback && playback.forall(frame => frame.phase.isDefined && frame.control.isDefined)
  val events = if reliable then detail.events else Vector.empty
  val allPasses = reliable && detail.contactTrackingComplete.contains(true)
  lazy val tracked = reliable && MatchSequence.complete(playback)

  lazy val outcomes = Passing.outcomes(events, playback, teams)
  lazy val periods = if tracked then Possessions.periods(events, playback, teams) else Vector.empty
  lazy val changes = Possessions.changes(periods, outcomes, events)
  lazy val movement = new MovementAnalysis(detail, if completePlayback then playback else Vector.empty, tracked)
  lazy val pitch = new PitchAnalysis(fixture, detail, playback, outcomes, reliable, tracked)
