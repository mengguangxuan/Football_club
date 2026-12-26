package services.system

import cats.effect.{IO, IOApp}
import services.athlete.api.GetAthletesMessage
import services.career.api.{CreateVersionedCareerMessage, GetCareerMessage}
import services.career.objects.{CareerEvent, CareerId}
import services.career.objects.apiTypes.WorldWrite
import services.squad.api.{GetMarketSquadsMessage, GetRegisteredSquadMessage, TransferAthleteMessage}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.timeline.api.{GetRevisionPageMessage, ResolveRevisionMessage}
import services.timeline.objects.ReadAt
import SmokeData.*
import services.finance.OfflineDecision
import services.finance.api.NegotiateTransferMessage

object VersionedCareerSmoke extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    val create = CreateVersionedCareerMessage(WorldWrite(world, -1, "create"), world.value, setup)
    val player = homeRoster(5)
    val other = CareerId("independent")
    val transfer = TransferAthleteMessage(WorldWrite(world, 0, "move"), world.value, player.id, away)
    def members(at: ReadAt, club: TeamId) =
      db.runTransaction(GetRegisteredSquadMessage(at, club, at.instant).plan).map(_.fold(e => throw new AssertionError(e), identity))
    def read(id: CareerId, revision: Option[Long] = None) =
      db.runTransaction(ResolveRevisionMessage(id, revision).plan).map(_.toOption.get)
    for
      _ <- db.initialize(VersionedStore.initialize)
      invalid = create.copy(input = setup.copy(squads = setup.squads :+ setup.squads.head))
      rejected <- db.runTransaction(invalid.plan)
      noOwner <- db.runTransaction(GetCareerMessage(world, world.value).plan)
      noTimeline <- db.runTransaction(ResolveRevisionMessage(world).plan)
      _ <- IO(assert(rejected.isLeft && noOwner.isLeft && noTimeline.isLeft))
      opened <- db.runTransaction(create.plan)
      again <- db.runTransaction(create.plan)
      separate <- db.runTransaction(create.copy(write = create.write.copy(worldId = other), actor = other.value).plan)
      _ <- IO(assert(opened.exists(_.revision == 0) && opened == again && separate.isRight))
      original <- read(world)
      registered <- members(original, home)
      _ <- IO(assert(registered.members == homeRoster.map(_.id).toSet && registered.coach.exists(_.coachId == coach)))
      unauthorized <- db.runTransaction(transfer.copy(actor = other.value).plan)
      missing <- db.runTransaction(transfer.copy(athleteId = AthleteId("unknown")).plan)
      same <- db.runTransaction(transfer.copy(teamId = home).plan)
      before <- read(world)
      _ <- IO(assert(unauthorized.isLeft && missing.isLeft && same.isLeft && before == original))
      moved <- db.runTransaction(transfer.plan)
      retry <- db.runTransaction(transfer.plan)
      altered <- db.runTransaction(transfer.copy(teamId = home).plan)
      _ <- IO(assert(moved.exists(_.revision == 1) && retry == moved && altered.isLeft))
      current <- read(world)
      past <- read(world, Some(0))
      first <- members(past, home)
      second <- members(current, home)
      destination <- members(current, away)
      otherAt <- read(other)
      separateTeam <- members(otherAt, home)
      athlete <- db.runTransaction(GetAthletesMessage(current, Set(player.id)).plan)
      _ <- IO {
        assert(past.instant == current.instant && past == original)
        assert(first == registered && separateTeam == registered)
        assert(!second.members(player.id) && destination.members(player.id))
        assert(athlete.contains(Vector(player)))
      }
      inquiry = NegotiateTransferMessage(WorldWrite(world, 1, "ask"), world.value, home, away, player.id, None, "")
      ask <- db.runTransaction(OfflineDecision(inquiry)(_))
      quote <- ask.toOption.get
      quoted <- db.runTransaction(quote.plan)
      bid <- db.runTransaction(OfflineDecision(inquiry.copy(write = WorldWrite(world, quoted.toOption.get.revision, "bid"), offerEur = Some(1300000)))(_))
      agreement <- bid.toOption.get
      agreed <- db.runTransaction(agreement.plan)
      back <- db.runTransaction(transfer.copy(write = WorldWrite(world, agreed.toOption.get.revision, "return"), teamId = home).plan)
      last <- read(world)
      backHome <- members(last, home)
      historic <- members(current, away)
      market <- db.runTransaction(GetMarketSquadsMessage(current).plan)
      returned <- db.runTransaction(GetMarketSquadsMessage(last).plan)
      _ <- IO {
        assert(market.exists(_.filter(_.athleteId == player.id).map(_.teamId) == Vector(away)))
        assert(returned.exists(_.filter(_.athleteId == player.id).map(_.teamId) == Vector(home)))
      }
      log <- db.runTransaction(GetRevisionPageMessage(world, -1, 10).plan)
      _ <- IO {
        assert(back.exists(_.revision == 6) && last.instant == current.instant.plusSeconds(2400) && backHome.members(player.id) && historic.members(player.id))
        assert(log.exists(_.entries.flatMap(_.events) == Vector(CareerEvent.Created,
          CareerEvent.AthleteTransferred(player.id, away), CareerEvent.TransferDiscussed(home, player.id),
          CareerEvent.CalendarAdvanced, CareerEvent.TransferDiscussed(home, player.id),
          CareerEvent.CalendarAdvanced, CareerEvent.AthleteTransferred(player.id, home))))
        println("Versioned career opened, transferred twice with timed negotiations and checked across two independent careers")
      }
    yield ()
  }
