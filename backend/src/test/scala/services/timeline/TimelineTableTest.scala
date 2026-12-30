package services.timeline

import cats.effect.{IO, IOApp, Resource}
import java.sql.DriverManager
import java.time.Instant
import services.career.objects.{CareerEvent, CareerId}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.timeline.api.InitializeTimelineMessage
import services.timeline.objects.{Operation, ReadAt, WriteStep}
import services.timeline.tables.OperationTable.OperationTable
import services.timeline.tables.RevisionTable.RevisionTable
import services.timeline.tables.TimelineEventTable.TimelineEventTable
import services.timeline.tables.TimelineHeadTable.TimelineHeadTable

object TimelineTableTest extends IOApp.Simple:
  def run: IO[Unit] = Resource.fromAutoCloseable(IO.blocking {
    Class.forName("org.sqlite.JDBC")
    DriverManager.getConnection("jdbc:sqlite::memory:")
  }).use { c =>
    val world = CareerId("test")
    val start = Instant.ofEpochSecond(17, 38)
    val initial = ReadAt(world, -1, start)
    val write = WorldWrite(world, -1, "init")
    val op = new Operation.Pending(write, initial, "request", c, false)
    val step = new WriteStep(op, initial, initial.copy(revision = 0))
    val events = Vector(CareerEvent.Created, CareerEvent.CalendarAdvanced)
    val receipt = WorldUpdate(world, 0, events)
    for
      _ <- InitializeTimelineMessage().plan(c) *> InitializeTimelineMessage().plan(c)
      _ <- TimelineHeadTable.create(c, world, start)
      before <- TimelineHeadTable.current(c, world)
      reverse <- TimelineHeadTable.advance(c, initial, start.minusNanos(1))
      moved <- TimelineHeadTable.advance(c, initial, start)
      stale <- TimelineHeadTable.advance(c, initial, start)
      _ <- IO(assert(before.contains(initial) && !reverse && moved && !stale))
      _ <- RevisionTable.insert(c, step)
      _ <- TimelineEventTable.append(c, step, events)
      _ <- OperationTable.finish(c, op, receipt)
      found <- OperationTable.find(c, write)
      entries <- TimelineEventTable.list(c, world, -1, 0)
      when <- RevisionTable.atTime(c, world, start)
      earlier <- RevisionTable.atTime(c, world, start.minusNanos(1))
      _ <- IO {
        assert(found.contains("request" -> receipt) && entries.map(_._2) == events)
        assert(when.contains(step.at) && earlier.isEmpty)
        println("Timeline table checks passed")
      }
    yield ()
  }
