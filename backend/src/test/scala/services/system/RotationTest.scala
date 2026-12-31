package services.system

import cats.effect.{IO, IOApp}
import io.circe.syntax.*
import services.athlete.api.GetConditionHistoryMessage
import services.athlete.objects.{AthleteCondition, AthleteId}
import services.athlete.objects.apiTypes.ConditionSample
import services.career.api.CreateWorldMessage
import services.career.objects.CareerError
import services.matches.RotationFixtures
import services.matches.api.{GetPlayerAppearanceHistoryMessage, GetSharedPlayingTimeMessage}
import services.matches.objects.apiTypes.{AppearanceGame, SharedPlayingTime}
import services.squad.api.{GetAthleteClubHistoryMessage, GetRotationOverviewMessage}
import services.squad.objects.SquadMembership
import services.squad.objects.apiTypes.RotationPlayer
import services.system.api.APIMessage
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import services.training.api.ScheduleTrainingMessage
import services.training.objects.*
import SmokeData.*

object RotationTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    def ok[A](message: APIMessage[Either[CareerError, A]]) =
      db.runTransaction(message.plan).map(_.fold(e => throw new AssertionError(e), identity))
    val end = start.plusSeconds(900)
    val newcomer = homeRoster.head.copy(id = AthleteId("new"), condition = AthleteCondition(90, Some(end)))
    val transfer = start.plusSeconds(40)
    val opening = setup.copy(athletes = athletes :+ newcomer, squads = setup.squads ++ Vector(
      SquadMembership(newcomer.id, away, start, Some(transfer)), SquadMembership(newcomer.id, home, transfer, None)))
    val first = homeRoster(1).id
    val pair = Set(first, substitute)
    for
      opened <- ok(CreateWorldMessage(world, "open", opening))
      old <- ok(ResolveRevisionMessage(world))
      scheduled <- ok(ScheduleTrainingMessage(write(opened, "train"), world.value, TrainingId("recover"),
        home, start, end, TrainingContent.Foundation(FoundationExercise.Recovery), Set(first)))
      _ <- ok(AdvanceWorldMessage(write(scheduled, "time"), world.value, end))
      now <- ok(ResolveRevisionMessage(world))
      _ <- db.run(RotationFixtures.save(_, now.revision))
      all = GetPlayerAppearanceHistoryMessage(now, home, pair + newcomer.id, start, end)
      games <- ok(all)
      past <- ok(all.copy(at = old))
      window <- ok(all.copy(from = start.plusSeconds(10), until = start.plusSeconds(20)))
      conditions = GetConditionHistoryMessage(now, Set(first), start, end.plusNanos(1))
      changes <- ok(conditions)
      earlier <- ok(conditions.copy(at = old))
      baseline <- ok(conditions.copy(from = end))
      periods <- ok(GetAthleteClubHistoryMessage(now, Set(newcomer.id), start, end))
      current <- ok(GetAthleteClubHistoryMessage(now, Set(newcomer.id), transfer, end))
      overview <- ok(GetRotationOverviewMessage(now, home, start, end))
      shared = GetSharedPlayingTimeMessage(now, home, pair, start, end)
      time <- ok(shared)
      trio <- ok(shared.copy(ids = pair + homeRoster(10).id))
      outside <- ok(shared.copy(ids = pair + newcomer.id))
      invalid <- db.runTransaction(shared.copy(ids = Set(first)).plan)
      invalidRange <- db.runTransaction(all.copy(until = start).plan)
      snapshot <- ok(ResolveRevisionMessage(world))
      _ <- IO {
        assert(snapshot == now && past.isEmpty && invalid.isLeft && invalidRange.isLeft)
        assert(games.size == 5 && window == games.take(1))
        assert(games(3).players.isEmpty && games(3).opponent == away)
        assert(changes.map(_.condition.fitness) == Vector(80, 94) && earlier == changes.take(1))
        assert(baseline == changes && periods.map(_.teamId) == Vector(away, home) && current == periods.tail)
        val sub = overview.find(_.athleteId == substitute).get
        assert(sub.substituteEntries == 3 && sub.unused == 1 && sub.missing == 1 && sub.playedMs == 4500000L)
        val moved = overview.find(_.athleteId == newcomer.id).get
        assert(moved.outsideSquad == 3 && moved.notRegistered == 1 && moved.missing == 1 && moved.available)
        assert(time.knownGames == 4 && time.missingGames == 1 && time.sharedMs == 900000L)
        assert(time.intervals.map(_.matchId.value) == Vector("together"))
        assert(trio.knownGames == 4 && trio.sharedMs == 0 && trio.intervals.isEmpty)
        assert(outside.knownGames == 1 && outside.missingGames == 1 && outside.outsideSquad == 3)
        assert(games.asJson.as[Vector[AppearanceGame]].contains(games))
        assert(changes.asJson.as[Vector[ConditionSample]].contains(changes))
        assert(overview.asJson.as[Vector[RotationPlayer]].contains(overview))
        assert(time.asJson.as[SharedPlayingTime].contains(time))
      }
    yield ()
  }
