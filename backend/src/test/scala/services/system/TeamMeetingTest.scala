package services.system

import cats.effect.{IO, IOApp}
import io.circe.syntax.*
import services.career.api.{CreateVersionedCareerMessage, CreateWorldMessage}
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.dressingroom.api.*
import services.dressingroom.objects.*
import services.matches.RequestMatch
import services.squad.api.AppointCoachMessage
import services.squad.objects.{Coach, CoachControl, CoachId}
import services.system.api.APIMessage
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import SmokeData.*

object TeamMeetingTest extends IOApp.Simple:
  private val starter = homeRoster.head.id
  private val guests = Vector(starter, substitute)
  def run: IO[Unit] = checkWindow *> checkMeeting

  private def checkWindow = SmokeDatabase.use { db =>
    for
      initial <- db.runTransaction(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), world.value, SeasonData.opening).plan)
      ready <- db.runTransaction(AdvanceWorldMessage(write(initial.toOption.get, "move"), world.value, kickoff.minusSeconds(600)).plan)
      at <- db.runTransaction(ResolveRevisionMessage(world).plan).map(_.toOption.get)
      query = GetMatchMotivationMessage(at, home, Some(fixture), guests.toSet)
      neutral <- db.runTransaction(query.plan)
      foreign <- db.runTransaction(query.copy(matchId = Some(SeasonData.games(1).id)).plan)
      blocked <- db.runTransaction(HoldTeamMeetingMessage(write(ready.toOption.get, "late"), world.value,
        home, "轮换", "准备比赛", guests, Map.empty).plan)
      next <- db.runTransaction(ResolveRevisionMessage(world).plan)
      _ <- IO(assert(neutral.exists(v => v.size == 2 && v.forall(_.total == 0)) && foreign.isLeft &&
        blocked.isLeft && next.contains(at)))
    yield ()
  }

  private def checkMeeting = SmokeDatabase.use { db =>
    def ok[A](m: APIMessage[Either[CareerError, A]]) =
      db.runTransaction(m.plan).map(_.fold(e => throw new AssertionError(e), identity))
    val other = CoachId("next")
    for
      initial <- ok(CreateWorldMessage(world, "open", setup.copy(coaches = setup.coaches :+ Coach(other, "Next"))))
      a <- ok(RequestMatch(write(initial, "one"), None))
      b <- ok(RequestMatch(write(a, "two"), None))
      base <- ok(RequestMatch(write(b, "three"), None))
      at <- ok(ResolveRevisionMessage(world))
      letters <- ok(GetPlayerRequestsMessage(at, home))
      id = letters.find(_.athleteId == substitute).get.id
      query = GetMatchMotivationMessage(at, home, None, guests.toSet)
      before <- ok(query)
      meeting = HoldTeamMeetingMessage(write(base, "meeting"), world.value, home, "轮换", "说明轮换计划", guests,
        Map(id -> RequestReply.Promise))
      bad <- db.runTransaction(meeting.copy(participants = Vector(starter, starter)).plan)
      missing <- db.runTransaction(meeting.copy(participants = homeRoster.take(2).map(_.id)).plan)
      denied <- db.runTransaction(meeting.copy(actor = "other").plan)
      outside <- db.runTransaction(query.copy(candidates = Set(awayBench)).plan)
      failed <- db.runTransaction(c => meeting.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("rollback")): Either[CareerError, Unit])))
      empty <- ok(GetTeamMeetingsMessage(at, home))
      done <- ok(meeting)
      replay <- ok(meeting)
      now <- ok(ResolveRevisionMessage(world))
      old <- ok(GetTeamMeetingsMessage(at, home))
      saved <- ok(GetTeamMeetingsMessage(now, home))
      excluded <- ok(GetTeamMeetingsMessage(now, home, Some(homeRoster(1).id)))
      historical <- ok(GetTeamMeetingsMessage(now, home, until = Some(at.instant)))
      included <- ok(GetTeamMeetingsMessage(now, home, Some(substitute), Some(at.instant), Some(now.instant)))
      after <- ok(query.copy(at = now))
      _ <- IO {
        assert(bad.isLeft && missing.isLeft && denied.isLeft && outside.isLeft && failed.isLeft)
        assert(empty.isEmpty && old.isEmpty && done == replay && now.instant == at.instant.plusSeconds(900))
        assert(excluded.isEmpty && historical.isEmpty && included == saved)
        assert(saved.size == 1 && saved.head.responses.map(_._1) == guests && !saved.asJson.noSpaces.contains(letters.head.statement))
        assert(saved.asJson.as[Vector[TeamMeeting]].contains(saved))
        assert(before.exists(m => m.athleteId == starter && m.total == 15))
        assert(before.exists(m => m.athleteId == substitute && m.total == -30))
        assert(after.exists(m => m.athleteId == substitute && m.total == -20))
      }
      played <- ok(RequestMatch(write(done, "four"), Some(1800000)))
      latest <- ok(ResolveRevisionMessage(world))
      fulfilled <- ok(query.copy(at = latest))
      _ <- IO(assert(fulfilled.exists(m => m.athleteId == substitute && m.total == 10)))
      _ <- ok(AppointCoachMessage(write(played, "change"), world.value, home, other, CoachControl.Player))
      changed <- ok(ResolveRevisionMessage(world))
      hidden <- ok(GetTeamMeetingsMessage(changed, home))
      _ <- IO(assert(hidden.isEmpty))
    yield ()
  }
