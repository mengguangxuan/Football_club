package services.matches

import services.matches.objects.*
import services.matches.objects.apiTypes.PassConnection
import services.matches.utils.Passing
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

object PassingRegression:
  def verify(frame: MatchFrame): Unit =
    val a = AthleteId("a")
    val b = AthleteId("b")
    val c = AthleteId("c")
    val d = AthleteId("d")
    val home = TeamId("home")
    val away = TeamId("away")
    val teams = Map(a -> home, b -> home, c -> home, d -> away)
    val clock = MatchClock(1, 1)
    def kick(id: AthleteId) = Touch(id, None, TouchKind.IntentionalKick)
    val pass = Pass(kick(a), Some(b), None)
    val next = Pass(kick(b), Some(c), None)
    def run(facts: Vector[TimelineFact], frames: MatchFrame*) =
      Passing.outcomes(facts.map(f => Timed(clock, f, Some(4))), frames.toVector, teams)
    def sample(by: AthleteId) = frame.copy(clock = clock, engineStep = Some(5),
      phase = Some(PlayPhase.OpenPlay), control = Some(BallControl(Some(by))))
    val deflection = kick(d).copy(kind = TouchKind.Accidental)
    val redirected = run(Vector(pass, deflection), sample(c)).head
    assert(redirected.pass.fact.intendedReceiver.contains(b))
    assert(redirected.end.contains(Timed(clock, PassEnd.ReceivedBy(c), Some(5))))
    val consecutive = run(Vector(pass, next, Shot(kick(c), None)))
    assert(consecutive.flatMap(_.end.map(_.fact)) == Vector(PassEnd.ReceivedBy(b), PassEnd.ReceivedBy(c)))
    val intercepted = run(Vector(pass, Recovery(away, d)), sample(c)).head
    assert(intercepted.end.exists(_.fact == PassEnd.OpponentControl(d)))
    val out = sample(d).copy(phase = Some(PlayPhase.Preparing(RestartKind.ThrowIn)))
    val wentOut = run(Vector(pass, Recovery(away, d)), out).head
    assert(wentOut.end.exists(_.fact == PassEnd.OutOfPlay(RestartKind.ThrowIn)))
    val returned = run(Vector(pass), sample(a)).head
    assert(returned.end.exists(_.fact == PassEnd.ReturnedToPasser))
    assert(run(Vector(pass), sample(a).copy(engineStep = Some(4)), sample(b)).head.end.exists(_.fact == PassEnd.ReceivedBy(b)))
    assert(run(Vector(pass, Recovery(home, a)), sample(b)).head.end.exists(_.fact == PassEnd.ReceivedBy(b)))
    assert(run(Vector(pass, kick(c).copy(kind = TouchKind.Unverified)), sample(b)).head.end.isEmpty)
    assert(run(Vector(pass, kick(d)), sample(c)).head.end.isEmpty)
    assert(run(Vector(pass, deflection)).head.end.isEmpty)
    assert(run(Vector(pass.copy(touch = kick(a).copy(kind = TouchKind.Unverified)))).isEmpty)
    val interrupted = run(Vector(pass, HalfTime, Shot(kick(b), None))).head
    assert(interrupted.end.exists(_.fact == PassEnd.Interrupted))
    val summary = Passing.summary(Vector(redirected, redirected, intercepted, wentOut, returned, interrupted))
    assert(summary.attempts == 6 && summary.completed == 2 && summary.connections == Vector(PassConnection(c, 2)))
    assert(summary.opponentControl == 1 && summary.outOfPlay == 1 && summary.returnedToPasser == 1 && summary.unresolved == 1)
