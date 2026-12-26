package services.system

import cats.effect.{IO, IOApp}
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.CareerEvent
import services.career.objects.apiTypes.WorldWrite
import services.finance.OfflineDecision
import services.finance.api.RequestBudgetMessage
import services.matches.api.GetSeasonResultsMessage
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import services.training.api.ScheduleTrainingMessage
import services.training.objects.{FoundationExercise, TrainingContent, TrainingId}
import SmokeData.*
import SeasonData.*

object ActivityTimeRegression extends IOApp.Simple:
  def run: IO[Unit] = check(false) *> check(true)

  private def check(train: Boolean): IO[Unit] = SmokeDatabase.use { db =>
    val before = kickoff.minusSeconds(600)
    val other = games(1).copy(kickoff = before.plusSeconds(60))
    val input = opening.copy(fixtures = games.updated(1, other))
    val end = before.plusSeconds(300)
    for
      initial <- db.runTransaction(CreateVersionedCareerMessage(WorldWrite(world, -1, "open"), world.value, input).plan)
      ready <- db.runTransaction(AdvanceWorldMessage(write(initial.toOption.get, "prepare"), world.value, before).plan)
      base <- if !train then IO.pure(ready) else db.runTransaction(
        ScheduleTrainingMessage(write(ready.toOption.get, "session"), world.value, TrainingId("practice"), home,
          before, end, TrainingContent.Foundation(FoundationExercise.Recovery), Set(homeRoster.head.id)).plan)
      request = RequestBudgetMessage(write(base.toOption.get, "ask"), world.value, home, 1000000, "补强")
      job <- db.runTransaction(OfflineDecision(request, Some("conditional"))(_))
      decision <- job.toOption.get
      reply <- db.runTransaction(decision.plan)
      again <- db.runTransaction(decision.plan)
      now <- db.runTransaction(ResolveRevisionMessage(world).plan).map(_.toOption.get)
      window <- db.runTransaction(services.matches.api.CheckActivityWindowMessage(now, home).plan)
      _ <- IO(assert(window.isRight == train))
      results <- db.run(GetSeasonResultsMessage(now, season).plan)
      _ <- IO {
        assert(reply.isRight && reply == again, reply)
        assert(now.instant == (if train then end else kickoff), now)
        assert(results.map(_.matchId) == Vector(other.id))
        assert(reply.toOption.get.events.contains(CareerEvent.TrainingCompleted(TrainingId("practice"))) == train)
      }
    yield ()
  }
