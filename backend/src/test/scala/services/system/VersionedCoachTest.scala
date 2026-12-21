package services.system

import cats.effect.{IO, IOApp}
import cats.syntax.all.*
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.SaveRegisteredTacticMessage
import services.squad.api.{AppointRegisteredCoachMessage, GetRegisteredCoachMessage, GetRegisteredSquadMessage}
import services.squad.objects.{Coach, CoachAppointment, CoachControl, CoachId, TeamId}
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import SmokeData.*

object VersionedCoachTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    val replacement = CoachId("replacement")
    val future = CoachId("future")
    val injured = athletes.head.copy(condition = athletes.head.condition.copy(unavailableUntil = Some(kickoff)))
    val opening = setup.copy(
      athletes = athletes.updated(0, injured),
      coaches = setup.coaches ++ Vector(Coach(replacement, "Replacement"), Coach(future, "Future")),
      appointments = setup.appointments :+ CoachAppointment(future, away, kickoff, None, CoachControl.Computer))
    val create = CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), world.value, opening)
    val appoint = AppointRegisteredCoachMessage(WorldWrite(world, 0, "appoint"), world.value, home,
      replacement, CoachControl.Computer)
    def read = db.runTransaction(ResolveRevisionMessage(world).plan).map(_.toOption.get)
    for
      _ <- db.initialize(VersionedStore.initialize)
      _ <- db.runTransaction(create.plan).map(result => assert(result.isRight, result))
      base <- read
      before <- db.runTransaction(GetRegisteredSquadMessage(base, home, kickoff.minusNanos(1)).plan)
      available <- db.runTransaction(GetRegisteredSquadMessage(base, home, kickoff).plan)
      _ <- IO(assert(before.exists(s => s.members(injured.id) && !s.available(injured.id)) &&
        available.exists(_.available(injured.id))))
      _ <- List(appoint.copy(actor = "other"), appoint.copy(teamId = TeamId("missing")),
        appoint.copy(coachId = CoachId("missing")), appoint.copy(teamId = away),
        appoint.copy(coachId = future)).traverse_ { invalid =>
        db.runTransaction(invalid.plan).map(result => assert(result.isLeft))
      }
      failed <- db.runTransaction(c => appoint.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Rollback")): Either[CareerError, Unit])))
      afterFailure <- read
      _ <- IO(assert(failed.isLeft && afterFailure == base))
      saved <- db.runTransaction(appoint.plan)
      retry <- db.runTransaction(appoint.plan)
      altered <- db.runTransaction(appoint.copy(control = CoachControl.Player).plan)
      now <- read
      old <- db.runTransaction(GetRegisteredCoachMessage(base, home, start).plan)
      current <- db.runTransaction(GetRegisteredCoachMessage(now, home, start).plan)
      _ <- IO {
        assert(saved.exists(_.events == Vector(CareerEvent.CoachAppointed(home, replacement))))
        assert(saved == retry && altered.isLeft && now.revision == 1 && now.instant == base.instant)
        assert(old.contains(Some(setup.appointments.head)))
        assert(current.contains(Some(CoachAppointment(replacement, home, start, None, CoachControl.Computer))))
      }
      denied <- db.runTransaction(SaveRegisteredTacticMessage(WorldWrite(world, 1, "save"), world.value, home, tactic).plan)
      advanced <- db.runTransaction(AdvanceWorldMessage(WorldWrite(world, 1, "later"), world.value, kickoff).plan)
      occupied <- db.runTransaction(appoint.copy(write = WorldWrite(world, 2, "busy"), teamId = away).plan)
      restored <- db.runTransaction(appoint.copy(write = WorldWrite(world, 2, "restore"),
        coachId = coach, control = CoachControl.Player).plan)
      latest <- read
      previous <- db.runTransaction(GetRegisteredCoachMessage(latest, home, kickoff.minusNanos(1)).plan)
      active <- db.runTransaction(GetRegisteredCoachMessage(latest, home, kickoff).plan)
      allowed <- db.runTransaction(SaveRegisteredTacticMessage(WorldWrite(world, 3, "save"), world.value, home, tactic).plan)
      _ <- IO {
        assert(denied.isLeft && advanced.isRight && occupied.isLeft && restored.isRight)
        assert(previous.exists(_.exists(a => a.coachId == replacement && a.endsAt.contains(kickoff))))
        assert(active.exists(_.exists(a => a.coachId == coach && a.startsAt == kickoff)) && allowed.isRight)
      }
    yield ()
  }
