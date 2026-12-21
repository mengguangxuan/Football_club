package services.system

import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import services.career.objects.{CareerId, CareerSnapshot, CareerState}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.matches.objects.*
import services.matches.api.{AdvanceMatchMessage, ChangeMatchPlanMessage, GetMatchReportMessage}
import SmokeData.*

private[system] object ArchivedAnalysisRegression:
  def run(database: Database): IO[Unit] =
    val clock = MatchClock(0, 0, Some(0))
    val plans = Vector(MatchPlan(home, None, clock, tactic, a.lineup), MatchPlan(away, None, clock, tactic, b.lineup))
    val positions = plans.flatMap(_.lineup.starters).map(p => PlayerPosition(p.athleteId, PitchPoint(50, 50)))
    val frame = MatchFrame(clock, PitchPoint(50, 50), None, positions)
    val detail = DetailedMatch(MatchClock(90, 0), MatchResult(0, 0), plans, athletes, positions.map(_.athleteId).toSet,
      0, 0, Vector.empty, Vector(frame))
    val finished = Match(fixture, season, home, away, kickoff, MatchState.Finished(detail.score, Some(detail)))
    val worldId = CareerId("archived-analysis")
    val scorer = detail.plans.head.lineup.starters.head.athleteId
    val goal = MatchResult(1, 0)
    val sample = detail.frames.head.copy(players = Vector(PlayerPosition(scorer, PitchPoint(-1, 100))))
    val shot = Json.obj("Shot" -> Json.obj("athleteId" -> scorer.asJson)).as[ArchivedFact].fold(throw _, identity)
    val replay = detail.copy(score = goal,
      frames = Vector(sample, sample.copy(clock = MatchClock(0, 1))),
      events = Vector(Timed(MatchClock(1, 0), shot),
        Timed(MatchClock(1, 1), Goal(home, Some(GoalCredit.ScoredBy(scorer))))))
    val archived = finished.copy(id = MatchId("archived"), state = MatchState.Finished(goal, Some(replay)))
    val summary = finished.copy(id = MatchId("summary"), state = MatchState.Finished(goal, None))
    val active = finished.copy(state = MatchState.Playing(detail))
    val matches = Vector(archived, summary, active)
    val state = CareerState(kickoff, 91, athletes, setup.teams, setup.coaches, setup.squads, setup.appointments,
      Vector.empty, Vector(tactic), matches, Vector.empty, Vector.empty)
    val partial = archived.copy(state = MatchState.Playing(replay.copy(score = MatchResult(0, 0),
      frames = replay.frames.take(1), events = replay.events.take(1))))
    val first = CareerSnapshot(0, Vector.empty, state.copy(matches = Vector(partial, summary)))
    val snapshot = CareerSnapshot(1, Vector.empty, state)
    database.run { connection =>
      for
        _ <- WorldFrameTable.append(connection, worldId, Vector(first, snapshot), "archive", "{}", WorldUpdate(worldId, 1, Vector.empty))
        archive <- GetMatchReportMessage(worldId, archived.id).plan(connection)
        summaryOnly <- GetMatchReportMessage(worldId, summary.id).plan(connection)
        advance <- AdvanceMatchMessage(WorldWrite(worldId, 1, "advance"), active.id).plan(connection)
        change <- ChangeMatchPlanMessage(WorldWrite(worldId, 1, "change"), active.id, home, a).plan(connection)
        earlier <- WorldFrameTable.atRevision(connection, worldId, 0)
        history <- WorldFrameTable.history(connection, worldId, -1, 5)
        stored <- WorldFrameTable.latest(connection, worldId)
        _ <- IO {
          assert(archive.isLeft && summaryOnly.isLeft && advance.isLeft && change.isLeft)
          assert(earlier.contains(first) && stored.contains(snapshot))
          assert(history == Vector(first, snapshot))
        }
      yield ()
    }
