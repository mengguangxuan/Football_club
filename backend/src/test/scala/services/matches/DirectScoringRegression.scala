package services.matches

import services.matches.objects.*
import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.api.{GetMatchReportMessage, MatchQuery}
import services.matches.utils.DirectScoring
import services.squad.objects.{AthleteId, TeamId}

object DirectScoringRegression:
  def verifyCounts(fixture: Match, detail: DetailedMatch, connection: Connection): IO[Unit] =
    val team = fixture.home
    val starters = detail.plans.find(_.teamId == team).get.lineup.starters
    val passer = starters(0).athleteId
    val shooter = starters(1).athleteId
    def touch(id: AthleteId) = Touch(id, None, TouchKind.IntentionalKick)
    val events = Vector[Timed[TimelineFact]](
      Timed(MatchClock(0, 1, Some(5)), Pass(touch(passer), None, None), Some(2)),
      Timed(MatchClock(0, 1, Some(10)), Shot(touch(shooter), None), Some(5)),
      Timed(MatchClock(0, 2, Some(10)), Goal(team, Some(GoalCredit.ScoredBy(shooter))), Some(5)))
    val sample = detail.copy(clock = MatchClock(0, 3, Some(10)), events = events, score = MatchResult(1, 0))
    val playback = Vector(0, 5, 10).map(second => detail.frames.head.copy(
      clock = MatchClock(0, 0, Some(second)), phase = Some(PlayPhase.OpenPlay), control = Some(BallControl(None))))
    val query = GetMatchReportMessage(CareerId("direct-scoring"), fixture.id)
    def analyze(d: DetailedMatch, frames: Vector[MatchFrame]) =
      MatchQuery.recording(connection, fixture, d, frames).flatMap(play => query.plan(connection, play))
    for
      report <- analyze(sample, playback)
      partialReport <- analyze(sample.copy(contactTrackingComplete = None), playback)
      incomplete <- analyze(sample, playback.tail)
    yield
      val players = report.players
      assert(report.possession.isEmpty && players.forall(p => p.passLosses.isEmpty && p.interceptions.isEmpty))
      val creator = players.find(_.athleteId == passer).get
      assert(creator.keyPasses.contains(1) && creator.assists.contains(1))
      assert(creator.passing.exists(p => p.completed == 1 && p.connections.map(_.receiver) == Vector(shooter)))
      assert(players.filterNot(_.athleteId == passer).forall(_.passing.exists(_.attempts == 0)))
      assert(players.filterNot(_.athleteId == passer).forall(p => p.keyPasses.contains(0) && p.assists.contains(0)))
      val partial = partialReport.players
      assert(partial.flatMap(_.keyPasses) == Vector(1) && partial.flatMap(_.assists) == Vector(1))
      assert(partial.flatMap(_.passing).map(_.attempts) == Vector(1))
      assert(incomplete.possession.isEmpty)
      assert(incomplete.players.forall(p => p.passing.isEmpty && p.keyPasses.isEmpty && p.assists.isEmpty))

  def verify(frame: MatchFrame): Unit =
    val a = AthleteId("passer")
    val b = AthleteId("shooter")
    val c = AthleteId("target")
    val d = AthleteId("defender")
    val home = TeamId("home")
    val away = TeamId("away")
    val teams = Map(a -> home, b -> home, c -> home, d -> away)
    val clock = MatchClock(1, 1)
    def touch(id: AthleteId) = Touch(id, None, TouchKind.IntentionalKick)
    val pass = Pass(touch(a), Some(c), None)
    val shot = Shot(touch(b), None)
    val goal = Goal(home, Some(GoalCredit.ScoredBy(b)))
    def derive(facts: TimelineFact*) =
      DirectScoring.derive(facts.toVector.map(f => Timed(clock, f, Some(5))), Vector.empty, teams)

    val direct = derive(pass, touch(b), touch(b), shot, goal)
    assert(direct.keyPasses.map(_.pass.fact) == Vector(pass))
    assert(direct.scoringShots.map(_.shot.fact) == Vector(shot))
    assert(direct.assists == Vector(Assist(Timed(clock, pass, Some(5)), Timed(clock, goal, Some(5)))))
    assert(derive(pass, shot, goal).assists == direct.assists)
    val rebound = derive(pass, shot, shot, goal)
    assert(rebound.keyPasses.size == 1 && rebound.scoringShots.size == 1 && rebound.assists.isEmpty)
    val replacement = Pass(touch(c), Some(b), None)
    assert(derive(pass, replacement, shot, goal).assists.map(_.pass.fact) == Vector(replacement))
    val deflection = touch(d).copy(kind = TouchKind.Accidental)
    Vector[TimelineFact](touch(c), touch(d), deflection, Recovery(away, d), HalfTime,
      Foul(away, Some(d), Some(b), None), Clearance(touch(c)), FullTime).foreach { boundary =>
      assert(derive(pass, boundary, shot, goal).keyPasses.isEmpty)
    }
    assert(derive(pass, shot, deflection, goal).scoringShots.isEmpty)
    assert(derive(pass, Shot(touch(a), None)).keyPasses.isEmpty)
    assert(derive(pass, Shot(touch(d), None)).keyPasses.isEmpty)
    assert(derive(pass.copy(touch = touch(a).copy(kind = TouchKind.Unverified)), shot, goal).assists.isEmpty)
    assert(derive(pass, goal).assists.isEmpty)
    Vector(Goal(home, None), Goal(home, Some(GoalCredit.OwnGoalBy(d))),
      Goal(home, Some(GoalCredit.ScoredBy(c))), Goal(away, goal.credit)).foreach { unlinked =>
      assert(derive(pass, shot, unlinked).scoringShots.isEmpty)
    }
    val events = Vector[Timed[TimelineFact]](Timed(clock, pass), Timed(MatchClock(2, 1), shot))
    val sample = frame.copy(clock = MatchClock(1, 2, Some(5)), phase = Some(PlayPhase.OpenPlay),
      control = Some(BallControl(Some(b))))
    def keys(f: MatchFrame) = DirectScoring.derive(events, Vector(f), teams).keyPasses
    assert(keys(sample).nonEmpty)
    assert(keys(sample.copy(control = Some(BallControl(Some(d))))).isEmpty)
    assert(keys(sample.copy(phase = Some(PlayPhase.Stopped))).isEmpty)
