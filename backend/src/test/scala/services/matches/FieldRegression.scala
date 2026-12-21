package services.matches

import services.matches.objects.*
import services.matches.utils.{MovementAnalysis, PitchAnalysis, TurnoverEffects}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

object FieldRegression:
  def verify(): Unit =
    val home = TeamId("h")
    val away = TeamId("a")
    val a = AthleteId("a")
    val b = AthleteId("b")
    val clock = MatchClock(1, 0)
    val from = PitchPoint(20, 10)
    val touch = Touch(a, Some(from), TouchKind.IntentionalKick)
    val pass = Timed(clock, Pass(touch, Some(b), Some(PitchPoint(1, 1))), Some(2))
    val received = LocatedReception(pass, b, PitchPoint(90, 50))
    val passes = Vector(PassOutcome(pass, Some(Timed(clock, PassEnd.ReceivedBy(b), Some(4)))),
      PassOutcome(pass.copy(engineStep = Some(7)), None))
    val result = PitchAnalysis.progress(passes, Vector(received), true, Set(pass))
    assert(result.defensive.attempts == 2 && result.defensive.resolved == 1 && result.defensive.completed == 1)
    assert(result.closeOpponent.attempts == 1 && result.closeOpponent.completed == 1)
    assert(result.forward == 1 && result.progressive == 1 && result.wideIntoBox == 1)
    val opposite = PitchAnalysis.progress(passes, Vector(received), false)
    assert(opposite.attacking.attempts == 2 && opposite.forward == 0 && opposite.progressive == 0)
    assert(PitchAnalysis.progress(passes, Vector.empty, true).located == 0)
    assert(PitchAnalysis.inBox(PitchPoint(90, 55)) && !PitchAnalysis.inBox(PitchPoint(90, 95)))
    assert(PitchAnalysis.attack(PitchPoint(10, 80), false) == PitchPoint(90, 20))
    val loss = Turnover(TeamPossession(home, 1, 5, a, a), TeamPossession(away, 5, 9, b, b), Some(pass), None)
    def shot(id: AthleteId, step: Int) = Timed(clock, Shot(touch.copy(by = id), None), Some(step))
    val goal = Timed(clock, Goal(away, None), Some(9))
    val facts = Vector(shot(b, 5), shot(a, 6), shot(b, 8), goal, shot(b, 10))
    val impact = TurnoverEffects.derive(Vector(loss), facts, Map(a -> home, b -> away), (_, _) => None).head
    assert(impact.at.isEmpty && impact.shots == Vector(shot(b, 8)) && impact.goal.contains(goal))
    val stopped = loss.copy(after = loss.after.copy(endStep = 7))
    val safe = TurnoverEffects.derive(Vector(stopped), facts, Map(a -> home, b -> away), (_, _) => Some(from)).head
    assert(safe.at.contains(from) && safe.shots.isEmpty && safe.goal.isEmpty)
    def frame(step: Int, x: Double, owner: AthleteId): MatchFrame =
      MatchFrame(clock, 0, 1, BallMotion(PitchPoint(x, 50), None, None, None), Vector.empty,
        control = Some(BallControl(Some(owner))), phase = Some(PlayPhase.OpenPlay), engineStep = Some(step))
    def afterCarry(mid: AthleteId) = TurnoverEffects.derive(Vector(loss.copy(lostPass = None)), Vector.empty,
      Map(a -> home, b -> away), (_, _) => None,
      Vector(frame(2, 10, a), frame(3, 12, mid), frame(4, 14, a))).head.afterCarry
    assert(afterCarry(a).contains(true) && afterCarry(b).isEmpty)

    val empty = DetailedMatch(clock, MatchResult(0, 0), Vector.empty, Vector.empty, Set.empty, 0, 0,
      Vector.empty, Vector.empty, Some(MatchSimulation.Grf))
    val fixture = Match(MatchId("test"), services.competition.objects.SeasonId("test"), home, away,
      java.time.Instant.EPOCH, MatchState.Playing(empty))
    val corner = PlayPhase.Preparing(RestartKind.Corner)
    def sample(step: Int, x: Double, speed: Double, phase: PlayPhase) =
      val point = PitchPoint(x, 1)
      frame(step, x, a).copy(clock = MatchClock(0, 0, Some(step)), ball = BallMotion(point, None, None, None),
        players = Vector(PlayerPosition(a, point)), phase = Some(phase), intermediate = Some(Vector.empty),
        motion = Some(Vector(PlayerMotion(a, PitchDirection(speed / 10 / 1.088, 0)))))
    val play = Vector(sample(0, 20, 0, PlayPhase.OpenPlay), sample(1, 20.5, 8, PlayPhase.OpenPlay),
      sample(2, 21, 8, PlayPhase.OpenPlay), sample(3, 99, 0, corner), sample(4, 99, 0, corner),
      sample(5, 50, 0, PlayPhase.OpenPlay), sample(6, 1, 0, corner))
    val pitch = new PitchAnalysis(fixture, empty, play, Vector.empty, true, true)
    assert(pitch.corners(home).contains(1) && pitch.corners(away).contains(1))
    assert(pitch.locate(3, a).isEmpty && pitch.locate(1, b).isEmpty)
    val movement = new MovementAnalysis(empty, play, true).movement(a, true).get
    assert(movement.running.exists(r => math.abs(r.metres - 1.088) < 0.001 &&
      r.sprintsFirstHalf == 1 && r.sprintsSecondHalf == 0 && r.highIntensityRuns == 1))
    assert(movement.progressiveCarries.contains(0))
    val carry = (0 to 12).map(i => sample(i, 10 + i, 6, PlayPhase.OpenPlay)).toVector
    val run = new MovementAnalysis(empty, carry, true)
    assert(run.movement(a, true).flatMap(_.progressiveCarries).contains(1))
    assert(run.movement(a, false).flatMap(_.progressiveCarries).contains(0))
