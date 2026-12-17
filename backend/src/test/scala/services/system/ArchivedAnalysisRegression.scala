package services.system

import cats.effect.IO
import services.career.objects.{CareerId, CareerSnapshot, CareerState}
import services.career.objects.apiTypes.WorldUpdate
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.matches.objects.*
import services.matches.api.{GetMatchAnalysisMessage, GetScoringRelationsMessage, GetTeamMatchStatsMessage}
import SmokeData.*

private[system] object ArchivedAnalysisRegression:
  def run(database: Database): IO[Unit] =
    val clock = MatchClock(0, 0, Some(0))
    val plans = Vector(MatchPlan(home, None, clock, tactic, a.lineup), MatchPlan(away, None, clock, tactic, b.lineup))
    val positions = plans.flatMap(_.lineup.starters).map(p => PlayerPosition(p.athleteId, PitchPoint(50, 50)))
    val frame = MatchFrame(clock, 0, 1, BallMotion(PitchPoint(50, 50), None, None, None), positions,
      phase = Some(PlayPhase.OpenPlay), engineStep = Some(0))
    val detail = DetailedMatch(MatchClock(90, 0), MatchResult(0, 0), plans, athletes, positions.map(_.athleteId).toSet,
      0, 0, Vector.empty, Vector(frame), Some(MatchSimulation.Grf), Some(true), Some(true))
    val finished = Match(fixture, season, home, away, kickoff, MatchState.Finished(detail.score, Some(detail)))
    val worldId = CareerId("archived-analysis")
    val scorer = detail.plans.head.lineup.starters.head.athleteId
    val goal = MatchResult(1, 0)
    val sample = detail.frames.head.copy(players = Vector(PlayerPosition(scorer, PitchPoint(-1, 100))))
    val replay = detail.copy(score = goal, simulation = None, shotTrackingComplete = None, contactTrackingComplete = None,
      frames = Vector(sample, sample.copy(clock = MatchClock(0, 1))),
      events = Vector(Timed(MatchClock(1, 0), Shot(Touch(scorer, None, TouchKind.Unverified), None)),
        Timed(MatchClock(1, 1), Goal(home, Some(GoalCredit.ScoredBy(scorer))))))
    val archived = finished.copy(id = MatchId("archived"), state = MatchState.Finished(goal, Some(replay)))
    val summary = finished.copy(id = MatchId("summary"), state = MatchState.Finished(goal, None))
    val grf = replay.copy(simulation = Some(MatchSimulation.Grf))
    val partial = finished.copy(id = MatchId("partial-shots"), state = MatchState.Finished(goal, Some(grf)))
    val scoreless = MatchResult(0, 0)
    val noShots = grf.copy(score = scoreless, events = Vector.empty)
    val untracked = finished.copy(id = MatchId("untracked-shots"), state = MatchState.Finished(scoreless, Some(noShots)))
    val tracked = finished.copy(id = MatchId("tracked-shots"), state = MatchState.Finished(scoreless,
      Some(noShots.copy(shotTrackingComplete = Some(true)))))
    val matches = Vector(archived, summary, partial, untracked, tracked)
    val state = CareerState(kickoff, 91, athletes, setup.teams, setup.coaches, setup.squads, setup.appointments,
      Vector.empty, Vector(tactic), matches, Vector.empty, Vector.empty)
    val snapshot = CareerSnapshot(0, Vector.empty, state)
    database.run { connection =>
      for
        _ <- services.matches.DirectScoringRegression.verifyCounts(finished, detail, connection)
        _ <- WorldFrameTable.append(connection, worldId, Vector(snapshot), "archive", "{}", WorldUpdate(worldId, 0, Vector.empty))
        archive <- GetMatchAnalysisMessage(worldId, archived.id).plan(connection)
        simpleTeams <- GetTeamMatchStatsMessage(worldId, summary.id).plan(connection)
        simpleScoring <- GetScoringRelationsMessage(worldId, summary.id).plan(connection)
        summaryOnly <- GetMatchAnalysisMessage(worldId, summary.id).plan(connection)
        partialStats <- GetMatchAnalysisMessage(worldId, partial.id).plan(connection)
        untrackedStats <- GetMatchAnalysisMessage(worldId, untracked.id).plan(connection)
        trackedStats <- GetMatchAnalysisMessage(worldId, tracked.id).plan(connection)
        _ <- IO {
          val stats = archive.toOption.flatMap(_.find(_.athleteId == scorer)).get
          assert(stats.recordedGoals == 1 && stats.recordedShots.contains(1) && stats.recoveries.isEmpty)
          assert(stats.field.isEmpty && stats.movement.isEmpty && stats.finalFitness.isEmpty)
          assert(stats.assists.isEmpty && stats.keyPasses.isEmpty)
          assert(stats.passing.isEmpty)
          assert(stats.passLosses.isEmpty && stats.interceptions.isEmpty)
          assert(stats.heatmap(5)(0) == 1 && stats.heatmap.map(_.sum).sum == 1)
          assert(summaryOnly == Right(Vector.empty) && simpleTeams == Right(Vector.empty))
          assert(simpleScoring == Right(ScoringRelations(Vector.empty, Vector.empty, Vector.empty)))
          assert(partialStats.toOption.get.flatMap(_.recordedShots) == Vector(1))
          assert(untrackedStats.toOption.get.forall(_.recordedShots.isEmpty))
          assert(trackedStats.toOption.get.forall(_.recordedShots.contains(0)))
        }
      yield ()
    }
