package services.system

import cats.syntax.all.*
import cats.effect.{IO, IOApp}
import services.career.api.{CreateVersionedCareerMessage, GetCareerMessage}
import services.career.objects.{CareerError, CareerId}
import services.career.objects.apiTypes.WorldWrite
import services.competition.api.{GetSeasonMessage, GetStandingsMessage}
import services.matches.api.{GetNextKickoffMessage, GetSeasonResultsMessage, GetTeamFixturesMessage, ResolveMatchSummaryMessage}
import services.matches.objects.MatchState
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import SmokeData.*
import SeasonData.*

object VersionedSeasonTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    val create = CreateVersionedCareerMessage(WorldWrite(world, -1, "create"), world.value, opening)
    val advance = AdvanceWorldMessage(WorldWrite(world, 0, "advance"), world.value, kickoff)
    val first = games.head
    val finish = ResolveMatchSummaryMessage(WorldWrite(world, 1, "finish"), first.id)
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
      early <- db.runTransaction(finish.copy(write = WorldWrite(world, 0, "early")).forActor(world.value).plan)
      reached <- db.runTransaction(advance.plan)
      _ <- IO(assert(skipped.isLeft && early.isLeft && reached.exists(_.revision == 1)))
      rolledBack <- db.runTransaction(c => finish.forActor(world.value).plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Injected failure")): Either[CareerError, Unit])))
      unchanged <- read
      _ <- IO(assert(rolledBack.isLeft && unchanged.revision == 1))
      saved <- db.runTransaction(finish.forActor(world.value).plan)
      retry <- db.runTransaction(finish.forActor(world.value).plan)
      duplicate <- db.runTransaction(finish.copy(write = WorldWrite(world, 2, "duplicate")).forActor(world.value).plan)
      blocked <- db.runTransaction(advance.copy(write = WorldWrite(world, 2, "later"), target = kickoff.plusSeconds(1)).plan)
      _ <- IO(assert(saved.exists(_.revision == 2) && saved == retry && duplicate.isLeft && blocked.isLeft))
      current <- read
      previous <- db.runTransaction(GetStandingsMessage(unchanged, season).plan)
      standings <- db.runTransaction(GetStandingsMessage(current, season).plan)
      results <- db.run(GetSeasonResultsMessage(current, season).plan)
      past <- db.runTransaction(GetTeamFixturesMessage(base, first.home, kickoff, competition.endsAt).plan)
      now <- db.runTransaction(GetTeamFixturesMessage(current, first.away, kickoff, competition.endsAt).plan)
      _ <- IO {
        assert(results.size == 1 && results.head.matchId == first.id)
        val score = results.head.result
        assert(past.contains(Vector(first)) && now.contains(Vector(first.copy(state = MatchState.Finished(score, None)))))
        assert(previous.exists(_.toSet == rows.toSet))
        val table = standings.toOption.get.map(row => row.teamId -> row).toMap
        assert(table.values.count(_.played == 38) == 2)
        assert(table(first.home).goalsFor == score.homeGoals && table(first.away).goalsFor == score.awayGoals)
        assert(table(first.home).points == 37 + (if score.homeGoals > score.awayGoals then 3
          else if score.homeGoals == score.awayGoals then 1 else 0))
      }
      _ <- games.tail.zipWithIndex.traverse_ { (game, index) =>
        val command = finish.copy(write = WorldWrite(world, 2L + index, game.id.value), matchId = game.id)
        db.runTransaction(command.forActor(world.value).plan).map(response => assert(response.isRight, response))
      }
      complete <- read
      remaining <- db.run(GetNextKickoffMessage(complete, competition.endsAt).plan)
      finalTable <- db.runTransaction(GetStandingsMessage(complete, season).plan)
      moved <- db.runTransaction(advance.copy(write = WorldWrite(world, 11, "later"), target = kickoff.plusSeconds(1)).plan)
      _ <- IO(assert(remaining.isEmpty && finalTable.exists(_.forall(_.played == 38)) && moved.exists(_.revision == 12)))
    yield ()
  }
