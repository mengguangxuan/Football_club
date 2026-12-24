package services.system

import services.tactics.objects.TacticId
import cats.effect.{IO, IOApp}
import services.athlete.api.GetAthletesMessage
import services.career.api.CreateWorldMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldUpdate
import services.system.api.APIMessage
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage}
import services.training.api.{GetTrainingSessionsMessage, ScheduleTrainingMessage}
import services.training.objects.*
import SmokeData.*

object TrainingRevisionTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    def ok[A](message: APIMessage[Either[CareerError, A]]): IO[A] =
      db.runTransaction(message.plan).map(_.fold(e => throw new AssertionError(e), identity))
    val end = start.plusSeconds(900)
    val first = homeRoster.head.id
    val second = homeRoster(1).id
    def session(v: WorldUpdate, id: String) =
      ScheduleTrainingMessage(write(v, id), world.value, TrainingId(id), home, start, end,
        TrainingContent.Foundation(FoundationExercise.Recovery), Set(first))
    for
      initial <- ok(CreateWorldMessage(world, "open", setup))
      saved <- ok(session(initial, "b"))
      overlap <- db.runTransaction(session(saved, "overlap").plan)
      tactical = session(saved, "a").copy(participants = Set(second),
        content = TrainingContent.Tactical(TacticalExercise.BuildUp, TacticId("opening-home"), 1, Set(slots(1).id)))
      foreign <- db.runTransaction(tactical.copy(content =
        TrainingContent.Tactical(TacticalExercise.BuildUp, TacticId("opening-away"), 1, Set(slots(1).id))).plan)
      _ <- IO(assert(overlap.isLeft && foreign.isLeft))
      ready <- ok(tactical)
      advance = AdvanceWorldMessage(write(ready, "finish"), world.value, end)
      rollback = CareerError.InvalidState("Rollback after training")
      aborted <- db.runTransaction[CareerError, Unit](c => advance.plan(c).map(_.flatMap(_ => Left(rollback))))
      base <- ok(ResolveRevisionMessage(world))
      prior <- ok(GetTrainingSessionsMessage(base, home))
      _ <- IO(assert(aborted == Left(rollback) && base.revision == ready.revision && prior.forall(_.state == TrainingState.Scheduled)))
      finished <- ok(advance)
      again <- ok(advance)
      middle <- ok(ResolveRevisionMessage(world, Some(ready.revision + 1)))
      current <- ok(ResolveRevisionMessage(world, time = Some(end)))
      partial <- ok(GetTrainingSessionsMessage(middle, home))
      players <- ok(GetAthletesMessage(current, Set(first, second)))
      _ <- IO {
        assert(finished == again && finished.revision == ready.revision + 2 && current.revision == finished.revision)
        assert(finished.events == Vector("a", "b").map(id => CareerEvent.TrainingCompleted(TrainingId(id))))
        assert(partial.head.state.isInstanceOf[TrainingState.Completed] && partial.last.state == TrainingState.Scheduled)
        assert(players.map(p => p.id -> p.condition.fitness).toMap == Map(first -> 94, second -> 73))
      }
    yield ()
  }
