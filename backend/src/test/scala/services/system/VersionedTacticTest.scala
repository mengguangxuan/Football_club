package services.system

import cats.effect.{IO, IOApp}
import cats.syntax.all.*
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.{CareerError, CareerEvent, CareerId}
import services.career.objects.apiTypes.WorldWrite
import services.matches.api.{GetTacticMessage, GetTeamTacticsMessage, SaveRegisteredTacticMessage}
import services.matches.objects.TeamInstructions
import services.timeline.api.{GetRevisionPageMessage, ResolveRevisionMessage}
import SmokeData.*

object VersionedTacticTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    def open(id: CareerId) = db.runTransaction(
      CreateVersionedCareerMessage(WorldWrite(id, -1, "open"), id.value, setup).plan)
    def read(id: CareerId) = db.runTransaction(ResolveRevisionMessage(id).plan).map(_.toOption.get)
    val other = CareerId("other")
    for
      _ <- db.initialize(VersionedStore.initialize)
      _ <- open(world)
      _ <- open(other)
      base <- read(world)
      independent <- read(other)
      initial <- db.run(GetTeamTacticsMessage(base, home).plan)
      opponent <- db.run(GetTeamTacticsMessage(base, away).plan)
      first = initial.head
      second = first.copy(version = 2, instructions = first.instructions.copy(defenseWidth = .85))
      save = SaveRegisteredTacticMessage(WorldWrite(world, 0, "save"), world.value, home, second)
      _ <- IO(assert(initial.size == 1 && first.instructions == TeamInstructions.default && opponent.head.id != first.id))
      _ <- List(save.copy(actor = other.value), save.copy(teamId = away, tactic = tactic),
        save.copy(tactic = opponent.head.copy(version = 2)), save.copy(tactic = second.copy(version = 3)),
        save.copy(tactic = second.copy(instructions = TeamInstructions(-1, 0)))).traverse_ { bad =>
          db.runTransaction(bad.plan).map(result => assert(result.isLeft))
        }
      rolledBack <- db.runTransaction(c => save.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Rollback after receipt")): Either[CareerError, Unit])))
      unchanged <- read(world)
      _ <- IO(assert(rolledBack.isLeft && unchanged == base))
      saved <- db.runTransaction(save.plan)
      repeated <- db.runTransaction(save.plan)
      conflict <- db.runTransaction(save.copy(tactic = tactic).plan)
      _ <- IO(assert(saved.exists(_.revision == 1) && repeated == saved && conflict.isLeft))
      current <- read(world)
      old <- db.runTransaction(GetTacticMessage(current, home, first.id, 1).plan)
      future <- db.runTransaction(GetTacticMessage(base, home, first.id, 2).plan)
      wrongTeam <- db.runTransaction(GetTacticMessage(current, away, first.id, 2).plan)
      latest <- db.run(GetTeamTacticsMessage(current, home).plan)
      historic <- db.run(GetTeamTacticsMessage(base, home).plan)
      separate <- db.run(GetTeamTacticsMessage(independent, home).plan)
      log <- db.runTransaction(GetRevisionPageMessage(world, -1, 10).plan)
      _ <- IO {
        assert(old.contains(first) && future.isLeft && wrongTeam.isLeft)
        assert(latest == Vector(second) && historic == initial && separate == initial)
        assert(log.exists(_.entries.flatMap(_.events) == Vector(CareerEvent.Created, CareerEvent.TacticSaved(first.id, 2))))
      }
      attempts <- List("a", "b").parTraverse { key =>
        db.runTransaction(save.copy(write = WorldWrite(world, 1, key), tactic = tactic).plan)
      }
      last <- read(world)
      both <- db.run(GetTeamTacticsMessage(last, home).plan)
      _ <- IO(assert(attempts.count(_.isRight) == 1 && last.revision == 2 && both.toSet == Set(second, tactic)))
    yield ()
  }
