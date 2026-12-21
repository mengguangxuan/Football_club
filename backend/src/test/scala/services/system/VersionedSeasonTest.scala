package services.system

import cats.syntax.all.*
import cats.effect.{IO, IOApp}
import services.career.api.{CreateVersionedCareerMessage, GetCareerMessage}
import services.career.objects.{CareerError, CareerId, ImportedOpening}
import services.career.objects.apiTypes.WorldWrite
import services.competition.api.{GetSeasonMessage, GetStandingsMessage}
import services.competition.objects.{CompetitionSeason, PointsRule, Standing}
import services.matches.api.{GetNextKickoffMessage, GetSeasonResultsMessage, GetTeamFixturesMessage, ResolveRegisteredMatchSummaryMessage}
import services.matches.objects.{Match, MatchId, MatchState}
import services.squad.objects.{SquadMembership, Team, TeamId}
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import SmokeData.*

object VersionedSeasonTest extends IOApp.Simple:
  private val clubs = Vector.tabulate(20)(i => Team(TeamId(s"club$i"), s"Club $i"))
  private val players = clubs.map(t => t.id -> roster(t.id))
  private val league = setup.copy(teams = clubs, coaches = Vector.empty, appointments = Vector.empty,
    athletes = players.flatMap(_._2),
    squads = players.flatMap((team, squad) => squad.map(a => SquadMembership(a.id, team, start, None))))
  private val rows = clubs.map(t => Standing(t.id, 37, 0, 37, 0, 0, 0, 37))
  private val competition = CompetitionSeason(season, "League", start, kickoff.plusSeconds(3600),
    clubs.map(_.id).toSet, PointsRule(3, 1, 0), Some(rows))
  private val games = Vector.tabulate(10)(i =>
    Match(MatchId(s"game$i"), season, clubs(i).id, clubs(i + 10).id, kickoff, MatchState.Scheduled))
  private val opening = ImportedOpening("test", league, competition, games)

  def run: IO[Unit] = SmokeDatabase.empty { db =>
    val create = CreateVersionedCareerMessage(WorldWrite(world, -1, "create"), world.value, opening)
    val advance = AdvanceWorldMessage(WorldWrite(world, 0, "advance"), world.value, kickoff)
    val first = games.head
    val finish = ResolveRegisteredMatchSummaryMessage(WorldWrite(world, 1, "finish"), world.value, first.id)
    def read = db.runTransaction(ResolveRevisionMessage(world).plan).map(_.toOption.get)
    for
      _ <- db.initialize(VersionedStore.initialize)
      invalid = opening.copy(fixtures = games.updated(1, games(1).copy(id = first.id)))
      rejected <- db.runTransaction(create.copy(input = invalid).plan)
      absent <- db.runTransaction(GetCareerMessage(world, world.value).plan)
      _ <- IO(assert(rejected.isLeft && absent.isLeft))
      created <- db.runTransaction(create.plan)
      conflict <- db.runTransaction(create.copy(input = opening.copy(id = "changed")).plan)
      _ <- IO(assert(created.exists(_.revision == 0) && conflict.isLeft))
      base <- read
      other = base.copy(worldId = CareerId("other"))
      missing <- db.runTransaction(GetSeasonMessage(other, season).plan)
      empty <- db.run(GetNextKickoffMessage(other, kickoff).plan)
      before <- db.run(GetNextKickoffMessage(base, kickoff.minusNanos(1)).plan)
      at <- db.run(GetNextKickoffMessage(base, kickoff).plan)
      _ <- IO(assert(missing.isLeft && empty.isEmpty && before.isEmpty && at.contains(kickoff)))
      skipped <- db.runTransaction(advance.copy(target = kickoff.plusNanos(1)).plan)
      early <- db.runTransaction(finish.copy(write = WorldWrite(world, 0, "early")).plan)
      reached <- db.runTransaction(advance.plan)
      _ <- IO(assert(skipped.isLeft && early.isLeft && reached.exists(_.revision == 1)))
      rolledBack <- db.runTransaction(c => finish.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Injected failure")): Either[CareerError, Unit])))
      unchanged <- read
      _ <- IO(assert(rolledBack.isLeft && unchanged.revision == 1))
      saved <- db.runTransaction(finish.plan)
      retry <- db.runTransaction(finish.plan)
      duplicate <- db.runTransaction(finish.copy(write = WorldWrite(world, 2, "duplicate")).plan)
      blocked <- db.runTransaction(advance.copy(write = WorldWrite(world, 2, "later"), target = kickoff.plusSeconds(1)).plan)
      _ <- IO(assert(saved.exists(_.revision == 2) && saved == retry && duplicate.isLeft && blocked.isLeft))
      current <- read
      previous <- db.runTransaction(GetStandingsMessage(unchanged, season).plan)
      standings <- db.runTransaction(GetStandingsMessage(current, season).plan)
      results <- db.run(GetSeasonResultsMessage(current, season).plan)
      past <- db.run(GetTeamFixturesMessage(base, first.home, kickoff, competition.endsAt).plan)
      now <- db.run(GetTeamFixturesMessage(current, first.away, kickoff, competition.endsAt).plan)
      _ <- IO {
        assert(results.size == 1 && results.head.matchId == first.id)
        val score = results.head.result
        assert(past == Vector(first) && now == Vector(first.copy(state = MatchState.Finished(score, None))))
        assert(previous.exists(_.toSet == rows.toSet))
        val table = standings.toOption.get.map(row => row.teamId -> row).toMap
        assert(table.values.count(_.played == 38) == 2)
        assert(table(first.home).goalsFor == score.homeGoals && table(first.away).goalsFor == score.awayGoals)
        assert(table(first.home).points == 37 + (if score.homeGoals > score.awayGoals then 3
          else if score.homeGoals == score.awayGoals then 1 else 0))
      }
      _ <- games.tail.zipWithIndex.traverse_ { (game, index) =>
        val command = finish.copy(write = WorldWrite(world, 2L + index, game.id.value), matchId = game.id)
        db.runTransaction(command.plan).map(response => assert(response.isRight, response))
      }
      complete <- read
      remaining <- db.run(GetNextKickoffMessage(complete, competition.endsAt).plan)
      finalTable <- db.runTransaction(GetStandingsMessage(complete, season).plan)
      moved <- db.runTransaction(advance.copy(write = WorldWrite(world, 11, "later"), target = kickoff.plusSeconds(1)).plan)
      _ <- IO(assert(remaining.isEmpty && finalTable.exists(_.forall(_.played == 38)) && moved.exists(_.revision == 12)))
    yield ()
  }
