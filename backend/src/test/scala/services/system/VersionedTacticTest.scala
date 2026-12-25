package services.system

import services.tactics.api.{GetTacticMessage, GetTeamTacticsMessage, SaveTacticMessage}
import services.tactics.objects.TeamInstructions
import cats.effect.{IO, IOApp}
import cats.syntax.all.*
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.{CareerError, CareerEvent, CareerId}
import services.career.objects.apiTypes.WorldWrite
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
      initial <- db.runTransaction(GetTeamTacticsMessage(base, home).plan).map(_.toOption.get)
      opponent <- db.runTransaction(GetTeamTacticsMessage(base, away).plan).map(_.toOption.get)
      first = initial.head
      second = first.copy(version = 2, instructions = first.instructions.copy(defenseWidth = .85))
      save = SaveTacticMessage(WorldWrite(world, 0, "save"), world.value, home, SmokeData.proposalFor(second))
      _ <- IO(assert(initial.size == 1 && first.instructions == TeamInstructions.default && opponent.head.id != first.id))
      _ <- List(save.copy(actor = other.value), save.copy(teamId = away, proposal = proposalFor(tactic)),
        save.copy(proposal = proposalFor(opponent.head.copy(version = 2))), save.copy(proposal = proposalFor(second.copy(version = 3))),
        save.copy(proposal = proposalFor(second.copy(instructions = TeamInstructions(-1, 0))))).traverse_ { bad =>
          db.runTransaction(bad.plan).map(result => assert(result.isLeft))
        }
      rolledBack <- db.runTransaction(c => save.plan(c).map(_.flatMap(_ =>
        Left(CareerError.InvalidState("Rollback after receipt")): Either[CareerError, Unit])))
      unchanged <- read(world)
      _ <- IO(assert(rolledBack.isLeft && unchanged == base))
      saved <- db.runTransaction(save.plan)
      repeated <- db.runTransaction(save.plan)
      conflict <- db.runTransaction(save.copy(proposal = proposalFor(tactic)).plan)
      _ <- IO(assert(saved.exists(_.revision == 1) && repeated == saved && conflict.isLeft))
      current <- read(world)
      old <- db.runTransaction(GetTacticMessage(current, home, first.id, 1).plan)
      future <- db.runTransaction(GetTacticMessage(base, home, first.id, 2).plan)
      wrongTeam <- db.runTransaction(GetTacticMessage(current, away, first.id, 2).plan)
      latest <- db.runTransaction(GetTeamTacticsMessage(current, home).plan).map(_.toOption.get)
      historic <- db.runTransaction(GetTeamTacticsMessage(base, home).plan).map(_.toOption.get)
      separate <- db.runTransaction(GetTeamTacticsMessage(independent, home).plan).map(_.toOption.get)
      log <- db.runTransaction(GetRevisionPageMessage(world, -1, 10).plan)
      _ <- IO {
        assert(old.contains(first) && future.isLeft && wrongTeam.isLeft)
        assert(latest == Vector(second) && historic == initial && separate == initial)
        assert(log.exists(_.entries.flatMap(_.events) == Vector(CareerEvent.Created, CareerEvent.TacticSaved(first.id, 2))))
      }
      attempts <- List("a", "b").parTraverse { key =>
        db.runTransaction(save.copy(write = WorldWrite(world, 1, key), proposal = proposalFor(tactic)).plan)
      }
      last <- read(world)
      both <- db.runTransaction(GetTeamTacticsMessage(last, home).plan).map(_.toOption.get)
      _ <- IO(assert(attempts.count(_.isRight) == 1 && last.revision == 2 && both.toSet == Set(second, tactic)))
    yield ()
  }
