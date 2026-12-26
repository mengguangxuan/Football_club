package services.system

import cats.effect.{IO, IOApp}
import services.athlete.objects.AthleteId
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.finance.OfflineDecision
import services.finance.api.*
import services.squad.api.TransferAthleteMessage
import services.timeline.api.ResolveRevisionMessage
import SmokeData.*

object FinanceRegression extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    val star = homeRoster.head.copy(id = AthleteId("api-football-1100"))
    val initial = setup.copy(athletes = setup.athletes.map(a => if a.id == homeRoster.head.id then star else a),
      squads = setup.squads.map(m => if m.athleteId == homeRoster.head.id then m.copy(athleteId = star.id) else m))
    def read(revision: Option[Long] = None) = for
      at <- db.runTransaction(ResolveRevisionMessage(world, revision).plan)
      state <- db.runTransaction(GetClubFinancesMessage(at.toOption.get).plan)
    yield state.toOption.get
    def purchase(rev: Long) = TransferAthleteMessage(WorldWrite(world, rev, "buy"), world.value, awayBench, home)
    for
      _ <- db.runTransaction(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), world.value, initial).plan)
      before <- read()
      costly <- db.runTransaction(TransferAthleteMessage(WorldWrite(world, 0, "costly"), world.value, star.id, away).plan)
      _ <- IO(assert(costly.left.exists(_.toString.contains("预算不足"))))
      bypass <- db.runTransaction(purchase(0).copy(write = WorldWrite(world, 0, "direct")).plan)
      _ <- IO(assert(bypass.left.exists(_.toString.contains("协议"))))
      inquiry = NegotiateTransferMessage(WorldWrite(world, 0, "ask"), world.value, home, away, awayBench, None, "")
      deferral <- db.runTransaction(OfflineDecision(inquiry)(_))
      competing <- db.runTransaction(OfflineDecision(inquiry.copy(write = WorldWrite(world, 0, "race")))(_))
      ask <- deferral.toOption.get
      asked <- db.runTransaction(ask.plan)
      late <- competing.toOption.get
      conflict <- db.runTransaction(late.plan)
      _ <- IO(assert(conflict.isLeft))
      bid = (rev: Long, amount: Long) => inquiry.copy(write = WorldWrite(world, rev, s"bid$rev"), offerEur = Some(amount))
      rejected <- db.runTransaction(OfflineDecision(bid(asked.toOption.get.revision, 30000000))(_))
      _ <- IO(assert(rejected.left.exists(_.toString.contains("预算"))))
      bargain <- db.runTransaction(OfflineDecision(bid(asked.toOption.get.revision, 1000000))(_))
      counter <- bargain.toOption.get
      countered <- db.runTransaction(counter.plan)
      deal <- db.runTransaction(OfflineDecision(bid(countered.toOption.get.revision, 1150000))(_))
      accepted <- deal.toOption.get
      agreedAt <- db.runTransaction(accepted.plan)
      buy = purchase(agreedAt.toOption.get.revision)
      clock <- db.runTransaction(ResolveRevisionMessage(world).plan)
      _ <- IO(assert(clock.toOption.get.instant == start.plusSeconds(3600)))
      agreed <- read()
      _ <- IO {
        val replies = agreed.decisions.collect { case t: services.finance.objects.ClubDecision.Transfer => t }
        assert(replies.size == 3 && replies.forall(t => !t.ai))
        assert(replies.last.reply.contains(awayRoster.find(_.id == awayBench).get.profile.name))
        assert(replies.map(_.reply).distinct.size == 3)
      }
      rolled <- db.runTransaction { c =>
        buy.plan(c).map { result =>
          assert(result.isRight, result)
          Left(CareerError.InvalidState("rollback"))
        }
      }
      unchanged <- read()
      _ <- IO(assert(rolled.isLeft && unchanged == agreed))
      moved <- db.runTransaction(buy.plan)
      repeat <- db.runTransaction(buy.plan)
      past <- read(Some(0))
      now <- read()
      _ <- IO {
        assert(moved.isRight && moved == repeat && past == before && now.payments.size == 1)
        assert(now.budgets.find(_.teamId == home).get.availableEur == 23850000)
        assert(now.budgets.find(_.teamId == away).get.availableEur == 25920000)
        assert(now.payments.head.creditedEur == 920000)
        println("Finance: insufficient funds, rollback, replay, both balances and historical reads passed")
      }
      request = RequestBudgetMessage(write(moved.toOption.get, "board"), world.value, home, 1000000, "补强")
      job <- db.runTransaction(OfflineDecision(request, Some("conditional"))(_))
      decision <- job.toOption.get
      posted <- db.runTransaction(decision.plan)
      replay <- db.runTransaction(decision.plan)
      afterBoard <- db.runTransaction(ResolveRevisionMessage(world).plan)
      _ <- IO(assert(afterBoard.toOption.get.instant == start.plusSeconds(4500)))
      waiting <- read()
      again <- db.runTransaction(OfflineDecision(request.copy(write = write(posted.toOption.get, "again")))(_))
      _ <- IO(assert(posted.isRight && replay == posted && again.isLeft && waiting.budgets == now.budgets))
      _ <- db.runTransaction(TransferAthleteMessage(write(posted.toOption.get, "sell"), world.value, awayBench, away).plan)
      released <- read()
      _ <- IO(assert(released.budgets.find(_.teamId == home).get.extraEur == 1000000))
    yield ()
  }
