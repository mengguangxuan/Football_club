package services.matches

import cats.effect.{IO, IOApp, Resource}
import io.circe.syntax.*
import java.sql.DriverManager
import services.career.objects.CareerId
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchAppearances
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.system.SmokeData.*
import services.timeline.objects.ReadAt

object PlayingMatchTest extends IOApp.Simple:
  def run: IO[Unit] =
    Resource.fromAutoCloseable(IO.blocking {
      Class.forName("org.sqlite.JDBC")
      DriverManager.getConnection("jdbc:sqlite::memory:")
    }).use { c =>
      def at(r: Long) = ReadAt(world, r, kickoff)
      val other = CareerId("other")
      val coach = setup.appointments.head
      val plan = MatchPlan(home, Some(coach), tactic, a.lineup)
      val rival = MatchPlan(away, None, tactic, b.lineup)
      val detail = DetailedMatch(MatchClock(0, 0), ManagerPhase.PreMatch, MatchResult(0, 0),
        Vector(plan, rival), athletes, Vector.empty, Vector.empty)
      def confirmed(lineup: Lineup) =
        lineup.starters.map(p => PlayerState(p.athleteId, LineupStatus.OnField(p.slotId),
          Some(0), Some(5400000), 0.7, 0)) ++ lineup.substitutes.map(id =>
          PlayerState(id, LineupStatus.Substitute, None, None, 1.0, 0))
      val scheduled = Match(fixture, season, home, away, kickoff, MatchState.Scheduled)
      val active = scheduled.copy(state = MatchState.Playing(detail))
      val full = detail.copy(clock = MatchClock(5400000, 1), phase = ManagerPhase.FullTime,
        playerStates = confirmed(a.lineup) ++ confirmed(b.lineup))
      val finished = scheduled.copy(state = MatchState.Finished(full.score, Some(full)))
      val summary = scheduled.copy(id = MatchId("summary"), kickoff = kickoff.plusSeconds(1),
        state = MatchState.Finished(full.score, None))
      def recent(r: Long) = GetRecentMatchPlayersMessage(at(r), home, Some(coach)).plan(c)
      val latest = MatchId("latest")
      def checkFinalTick: IO[Unit] =
        val id = MatchId("final-tick")
        val changed = full.copy(playerStates = full.playerStates.reverse.map { p =>
          if p.athleteId == substitute then p.copy(status = LineupStatus.OnField(slots(10).id),
            enteredMs = Some(5400000), leftMs = Some(5400000))
          else if p.athleteId == homeRoster(10).id then p.copy(status = LineupStatus.Withdrawn)
          else if p.athleteId == homeRoster(9).id then p.copy(status = LineupStatus.Dismissed, leftMs = Some(1234))
          else p
        })
        val game = finished.copy(id = id, kickoff = kickoff.plusSeconds(3),
          state = MatchState.Finished(changed.score, Some(changed)))
        for
          _ <- MatchVersionTable.append(c, world, 6, Vector(game))
          team <- GetMatchPlayersMessage(at(6), id, home).plan(c)
          history <- recent(6)
          fatigue <- GetSettledPlayersMessage(at(6), id).plan(c)
          _ <- IO {
            val players = team.toOption.get
            assert(players.map(_.athleteId) == a.lineup.athleteIds)
            assert(players(9).started && players(9).status == LineupStatus.Dismissed && players(9).playedMs == 1234)
            assert(players(10).started && players(10).status == LineupStatus.Withdrawn)
            assert(!players.last.started && players.last.enteredMs.contains(5400000) && players.last.playedMs == 0)
            assert(history.map(_.matchId) == Vector(id, latest) && history.head.players.last.durationMs.contains(0))
            assert(fatigue.exists(ps => ps.size == 23 && ps.contains(history.head.players.last)))
          }
        yield ()

      def checkRoster: IO[Unit] = for
        before <- HasPlayingMatchMessage(at(1)).plan(c)
        during <- HasPlayingMatchMessage(at(2)).plan(c)
        after <- HasPlayingMatchMessage(at(3)).plan(c)
        isolated <- GetMatchMessage(at(4).copy(worldId = other), fixture).plan(c)
        roster <- GetMatchPlayersMessage(at(2), fixture, home).plan(c)
        missing <- GetMatchPlayersMessage(at(1), fixture, home).plan(c)
        wrongTeam <- GetMatchPlayersMessage(at(3), fixture, services.squad.objects.TeamId("other")).plan(c)
        settled <- GetSettledPlayersMessage(at(3), fixture).plan(c)
        stale <- GetSettledPlayersMessage(at(4), fixture).plan(c)
        _ <- IO {
          assert(!before && during && !after && isolated.contains(active))
          assert(roster.exists(ps => ps.map(_.athleteId) == a.lineup.athleteIds && ps.forall(_.enteredMs.isEmpty)))
          assert(missing.isLeft && wrongTeam.isLeft && stale.isLeft)
          assert(settled.exists(ps => ps.size == 22 && ps.forall(p => p.started && p.durationMs.contains(5400000))))
        }
      yield ()

      for
        _ <- InitializeMatchesMessage().plan(c)
        _ <- InitializeMatchesMessage().plan(c)
        empty <- MatchVersionTable.hasFixtures(c, world)
        _ <- MatchVersionTable.append(c, world, 1, Vector(scheduled))
        populated <- MatchVersionTable.hasFixtures(c, world)
        unrelated <- MatchVersionTable.hasFixtures(c, other)
        _ <- IO(assert(!empty && populated && !unrelated))
        _ <- MatchVersionTable.append(c, world, 2, Vector(active))
        _ <- MatchVersionTable.append(c, world, 3, Vector(finished))
        _ <- MatchVersionTable.append(c, world, 4, Vector(summary))
        _ <- MatchVersionTable.append(c, other, 1, Vector(active))
        _ <- MatchVersionTable.append(c, world, 5, Vector(finished.copy(id = latest, kickoff = kickoff.plusSeconds(2))))
        _ <- checkRoster
        _ <- checkFinalTick
        streak <- recent(5)
        last <- GetRecentMatchPlayersMessage(at(5), home, None).plan(c)
        isolatedHistory <- GetRecentMatchPlayersMessage(at(5).copy(worldId = other), home, None).plan(c)
        earlier <- recent(2)
        played <- recent(3)
        interrupted <- recent(4)
        different <- GetRecentMatchPlayersMessage(at(3), home, Some(coach.copy(startsAt = kickoff))).plan(c)
        _ <- IO {
          assert(earlier.isEmpty && played.map(_.matchId) == Vector(fixture))
          val team = played.head.players
          assert(played.asJson.as[Vector[MatchAppearances]].contains(played))
          assert(team.map(_.athleteId) == a.lineup.athleteIds && team.last.durationMs.isEmpty)
          assert(streak == Vector(MatchAppearances(latest, team, kickoff.plusSeconds(2))) && last == streak && isolatedHistory.isEmpty)
          assert(interrupted.isEmpty && different.isEmpty)
        }
      yield ()
    }
