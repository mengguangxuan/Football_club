package services.system

import cats.data.EitherT
import cats.effect.{IO, IOApp}
import cats.syntax.all.*
import io.circe.Json
import java.time.Instant
import services.career.objects.{CareerError, CareerEvent, CareerId}
import services.career.objects.apiTypes.WorldWrite
import services.timeline.api.*
import services.timeline.objects.{Operation, TimelineCommand}

object TimelineRegression extends IOApp.Simple:
  private val id = CareerId("timeline")
  private val start = Instant.ofEpochSecond(170, 67)
  private val create = BeginOperationMessage(WorldWrite(id, -1, "open"), "owner", TimelineCommand.CreateCareer,
    Json.obj(), Some(start))

  def run: IO[Unit] = SmokeDatabase.empty { db =>
    def execute(request: BeginOperationMessage, dates: Vector[Instant]) =
      db.runTransaction { connection =>
        (for
          decision <- EitherT(request.plan(connection))
          receipt <- decision match
            case Operation.Replay(update) => EitherT.rightT[IO, CareerError](update)
            case op: Operation.Pending =>
              for
                _ <- dates.traverse_ { date =>
                  for
                    step <- EitherT(ReserveRevisionMessage(op, date).plan(connection))
                    event = if step.at.revision == 0 then CareerEvent.Created else CareerEvent.CalendarAdvanced
                    _ <- EitherT(AppendEventsMessage(step, Vector(event)).plan(connection))
                  yield ()
                }
                result <- EitherT(FinishOperationMessage(op).plan(connection))
              yield result
        yield receipt).value
      }
    def advance(after: Long, op: String) = BeginOperationMessage(WorldWrite(id, after, op), "owner",
      TimelineCommand.AdvanceWorld, Json.obj("target" -> Json.fromLong(after + 1)))
    def read = db.runTransaction(ResolveRevisionMessage(id).plan)
    val clock = start.plusSeconds(1)
    val action = advance(0, "two")
    for
      _ <- db.initialize(InitializeTimelineMessage().plan)
      opened <- execute(create, Vector(start))
      _ <- IO(assert(opened.exists(_.revision == 0)))
      moved <- execute(action, Vector(clock, clock))
      replay <- execute(action, Vector.empty)
      conflict <- execute(action.copy(payload = Json.Null), Vector.empty)
      _ <- IO(assert(moved == replay && moved.exists(r => r.revision == 2 && r.events.size == 2) && conflict.isLeft))
      byTime <- db.runTransaction(ResolveRevisionMessage(id, time = Some(clock)).plan)
      exact <- db.runTransaction(ResolveRevisionMessage(id, Some(1)).plan)
      future <- db.runTransaction(ResolveRevisionMessage(id, time = Some(clock.plusNanos(1))).plan)
      _ <- IO(assert(byTime.exists(_.revision == 2) && exact.exists(_.revision == 1) && future.isLeft))
      page <- db.runTransaction(GetRevisionPageMessage(id, -1, 2).plan).map(_.toOption.get)
      _ <- IO(assert(page.nextAfter.contains(1) && page.throughRevision == 2))
      invalid <- execute(advance(2, "invalid"), Vector(clock.plusSeconds(2), clock))
      unchanged <- read
      _ <- IO(assert(invalid.isLeft && unchanged == byTime))
      missingReceipt <- db.runTransaction { c =>
        (for
          begin <- EitherT(advance(2, "incomplete").plan(c))
          step <- begin match
            case pending: Operation.Pending => EitherT(ReserveRevisionMessage(pending, clock).plan(c))
            case _ => throw new AssertionError("unexpected replay")
        yield step.at).value
      }.attempt
      still <- read
      _ <- IO(assert(missingReceipt.left.exists(_.getMessage.contains("FOREIGN KEY")) && still == unchanged))
      competing <- Vector("one", "other").parTraverse(key => execute(advance(2, key), Vector(clock.plusSeconds(1))))
      latest <- read
      _ <- IO(assert(competing.count(_.isRight) == 1 && competing.count(_.isLeft) == 1 && latest.exists(_.revision == 3)))
      next <- db.runTransaction(GetRevisionPageMessage(id, page.nextAfter.get, 10, Some(page.throughRevision)).plan)
      _ <- IO(assert(next.exists(p => p.nextAfter.isEmpty && p.entries.map(_.revision) == Vector(2L))))
      _ <- IO.println("Timeline atomicity, concurrency and paging passed")
    yield ()
  }
