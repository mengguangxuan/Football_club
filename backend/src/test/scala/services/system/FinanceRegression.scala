package services.system

import cats.effect.{IO, IOApp}
import services.athlete.objects.AthleteId
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.CareerError
import services.career.objects.apiTypes.WorldWrite
import services.finance.api.GetClubFinancesMessage
import services.squad.api.TransferAthleteMessage
import services.timeline.api.ResolveRevisionMessage
import SmokeData.*

object FinanceRegression extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    val star = awayRoster.head.copy(id = AthleteId("api-football-1100"))
    val initial = setup.copy(athletes = setup.athletes.map(a => if a.id == awayRoster.head.id then star else a),
      squads = setup.squads.map(m => if m.athleteId == awayRoster.head.id then m.copy(athleteId = star.id) else m))
    def read(revision: Option[Long] = None) = for
      at <- db.runTransaction(ResolveRevisionMessage(world, revision).plan)
      state <- db.runTransaction(GetClubFinancesMessage(at.toOption.get).plan)
    yield state.toOption.get
    val buy = TransferAthleteMessage(WorldWrite(world, 0, "buy"), world.value, awayBench, home)
    for
      _ <- db.runTransaction(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), world.value, initial).plan)
      before <- read()
      rejected <- db.runTransaction(buy.copy(athleteId = star.id).plan)
      _ <- IO(assert(rejected.left.exists(_.toString.contains("预算不足"))))
      rolled <- db.runTransaction { c =>
        buy.plan(c).map { result =>
          assert(result.isRight, result)
          Left(CareerError.InvalidState("rollback"))
        }
      }
      unchanged <- read()
      _ <- IO(assert(rolled.isLeft && unchanged == before))
      moved <- db.runTransaction(buy.plan)
      repeat <- db.runTransaction(buy.plan)
      past <- read(Some(0))
      now <- read()
      _ <- IO {
        assert(moved.isRight && moved == repeat && past == before && now.payments.size == 1)
        assert(now.budgets.find(_.teamId == home).get.availableEur == 24000000)
        assert(now.budgets.find(_.teamId == away).get.availableEur == 25800000)
        assert(now.payments.head.creditedEur == 800000)
        println("Finance: insufficient funds, rollback, replay, both balances and historical reads passed")
      }
    yield ()
  }
