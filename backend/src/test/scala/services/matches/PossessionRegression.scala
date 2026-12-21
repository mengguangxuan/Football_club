package services.matches

import services.matches.objects.*
import services.matches.utils.{MatchSequence, Passing, Possessions}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

object PossessionRegression:
  def verify(frame: MatchFrame): Unit =
    val home = TeamId("home")
    val away = TeamId("away")
    val a = AthleteId("a")
    val b = AthleteId("b")
    val d = AthleteId("d")
    val teams = Map(a -> home, b -> home, d -> away)
    def owned(id: AthleteId) = ControlReading(BallControl(Some(id)), PlayPhase.OpenPlay)
    val loose = ControlReading(BallControl(None), PlayPhase.OpenPlay)
    val dead = owned(d).copy(phase = PlayPhase.Preparing(RestartKind.ThrowIn))
    def sample(step: Int, end: ControlReading, earlier: ControlReading*) =
      frame.copy(clock = MatchClock(0, 0, Some(step)), engineStep = Some(step),
        control = Some(end.control), phase = Some(end.phase), intermediate = Some(earlier.toVector))
    val playback = Vector(sample(0, owned(a)), sample(3, loose, owned(b), loose),
      sample(6, owned(a), owned(d), dead), sample(7, loose))
    assert(MatchSequence.complete(playback))
    assert(!MatchSequence.complete(playback.updated(1, playback(1).copy(intermediate = None))))
    assert(!MatchSequence.complete(playback.patch(1, Nil, 1)))
    val pass = Pass(Touch(b, None, TouchKind.IntentionalKick), Some(a), None)
    val events = Vector[Timed[TimelineFact]](Timed(playback(1).clock, pass, Some(2)),
      Timed(playback(2).clock, Touch(d, None, TouchKind.IntentionalKick), Some(4)))
    val periods = Possessions.periods(events, playback, teams)
    assert(periods == Vector(TeamPossession(home, 0, 4, a, b), TeamPossession(away, 4, 5, d, d),
      TeamPossession(home, 6, 7, a, a)))
    val passes = Passing.outcomes(events, playback, teams)
    val changes = Possessions.changes(periods, passes, events)
    assert(changes.size == 1 && changes.head.lostPass.exists(_.fact == pass))
    assert(changes.head.interception.exists(_.fact.by == d))
    assert(Possessions.changes(periods, passes ++ passes, events).head.lostPass.isEmpty)
    val deflected = events.updated(1, Timed(playback(2).clock, Touch(d, None, TouchKind.Accidental), Some(4)))
    assert(Possessions.changes(periods, passes, deflected).head.interception.isEmpty)
    assert(Possessions.changes(periods, Vector.empty, events).head.lostPass.isEmpty)
    val halves = Vector(sample(0, owned(a)), sample(1, owned(b)).copy(clock = MatchClock(45, 0, Some(0))),
      sample(2, owned(d)).copy(clock = MatchClock(45, 0, Some(5))),
      sample(3, loose).copy(clock = MatchClock(45, 0, Some(10))))
    assert(Possessions.changes(Possessions.periods(Vector.empty, halves, teams), Vector.empty, events).isEmpty)
    val goal = Timed(playback(1).clock, Goal(home, None), Some(3))
    assert(Possessions.changes(Possessions.periods(Vector(goal), playback, teams), passes, events).isEmpty)
