package services.matches

import cats.effect.{IO, IOApp, Resource}
import java.sql.DriverManager
import services.career.objects.CareerId
import services.matches.api.*
import services.matches.objects.*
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
      val plan = MatchPlan(home, Some(coach), MatchClock(0, 0), tactic, a.lineup)
      val player = Player(fixture, home, substitute, false, 0, LineupStatus.Substitute)
      val detail = DetailedMatch(MatchClock(0, 0), ManagerPhase.PreMatch, MatchResult(0, 0),
        Vector(plan), Vector.empty, Vector(player, player.copy(teamId = away)), Vector.empty)
      val scheduled = Match(fixture, season, home, away, kickoff, MatchState.Scheduled)
      val active = scheduled.copy(state = MatchState.Playing(detail))
      val full = detail.copy(clock = MatchClock(5400000, 1), phase = ManagerPhase.FullTime)
      val finished = scheduled.copy(state = MatchState.Finished(full.score, Some(full)))
      val summary = scheduled.copy(id = MatchId("summary"), kickoff = kickoff.plusSeconds(1),
        state = MatchState.Finished(full.score, None))
      def recent(r: Long) = GetRecentMatchPlayersMessage(at(r), home, Some(coach)).plan(c)
      for
        _ <- InitializeMatchesMessage.plan(c)
        _ <- InitializeMatchesMessage.plan(c)
        _ <- MatchVersionTable.append(c, world, 1, Vector(scheduled))
        _ <- MatchVersionTable.append(c, world, 2, Vector(active))
        _ <- MatchVersionTable.append(c, world, 3, Vector(finished))
        _ <- MatchVersionTable.append(c, world, 4, Vector(summary))
        _ <- MatchVersionTable.append(c, other, 1, Vector(active))
        latest = MatchId("latest")
        _ <- MatchVersionTable.append(c, world, 5, Vector(finished.copy(id = latest, kickoff = kickoff.plusSeconds(2))))
        streak <- recent(5)
        last <- GetRecentMatchPlayersMessage(at(5), home, None).plan(c)
        isolatedHistory <- GetRecentMatchPlayersMessage(at(5).copy(worldId = other), home, None).plan(c)
        before <- HasPlayingMatchMessage(at(1)).plan(c)
        during <- HasPlayingMatchMessage(at(2)).plan(c)
        after <- HasPlayingMatchMessage(at(3)).plan(c)
        isolated <- GetMatchMessage(at(4).copy(worldId = other), fixture).plan(c)
        roster <- GetMatchPlayersMessage(at(2), fixture, home).plan(c)
        missing <- GetMatchPlayersMessage(at(1), fixture, home).plan(c)
        earlier <- recent(2)
        played <- recent(3)
        interrupted <- recent(4)
        different <- GetRecentMatchPlayersMessage(at(3), home, Some(coach.copy(startsAt = kickoff))).plan(c)
        _ <- IO {
          assert(!before && during && !after && isolated.contains(active))
          assert(roster.contains(Vector(player)) && missing.isLeft)
          assert(earlier.isEmpty && played == Vector(fixture -> Vector(player)))
          assert(streak == Vector(latest -> Vector(player)) && last == streak && isolatedHistory.isEmpty)
          assert(interrupted.isEmpty && different.isEmpty)
        }
      yield ()
    }
