package services.timeline.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import java.time.Instant
import services.career.objects.{CareerError, CareerEvent}
import services.matches.api.{GetMatchMessage, GetScheduledBeforeMessage, ResolveMatchSummaryMessage}
import services.matches.objects.{Match, MatchState}
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.CoachControl
import services.timeline.objects.{Operation, ReadAt, TimelineCommand}
import services.training.api.GetNextTrainingEndMessage

/** The activity, elapsed time, intervening fixtures and receipt share one transaction. */
private[timeline] object ActivityTime:
  private type Check[A] = EitherT[IO, CareerError, A]

  def elapse(c: Connection, op: Operation.Pending, actor: String, command: TimelineCommand, at: ReadAt,
      events: Vector[CareerEvent], seed: Long): Check[Unit] =
    if command.minutes > 0 then
      for
        training <- EitherT.liftF(GetNextTrainingEndMessage(at).plan(c))
        end = at.instant.plusSeconds(command.minutes * 60L)
        _ <- advance(c, op, actor, at, training.filter(_.isBefore(end)).getOrElse(end), seed)
      yield ()
    else if command == TimelineCommand.AdvanceMatch then
      events.collectFirst { case CareerEvent.MatchFinished(id) => id }.traverse_ { id =>
        EitherT(GetMatchMessage(at, id).plan(c)).flatMap { game =>
          game.state match
            case MatchState.Finished(_, Some(detail)) =>
              val end = game.kickoff.plusMillis(detail.clock.matchTimeMs).plusSeconds(15 * 60)
              advance(c, op, actor, at, end, seed)
            case _ => EitherT.leftT[IO, Unit](CareerError.InvalidState("缺少终场时钟"))
        }
      }
    else EitherT.rightT(())

  private def advance(c: Connection, op: Operation.Pending, actor: String, at: ReadAt, until: Instant, seed: Long): Check[Unit] =
    def current = EitherT(ResolveRevisionMessage(at.worldId).plan(c))
    def move(to: Instant): Check[Unit] = current.flatMap(now => AdvanceWorldMessage.move(c, op, now, to))
    for
      games <- EitherT.liftF[IO, CareerError, Vector[Match]](
        GetScheduledBeforeMessage(at, until).plan(c))
      fixtures <- games.traverse { game =>
        Vector(game.home, game.away).traverse { team =>
          EitherT(GetRegisteredCoachMessage(at, team, game.kickoff).plan(c))
        }.map(coaches => game -> coaches.flatten.exists(_.control == CoachControl.Player))
      }
      stop = fixtures.collectFirst { case (game, true) => game.kickoff }.getOrElse(until)
      _ <- fixtures.takeWhile(_._1.kickoff.isBefore(stop)).traverse_ { (game, _) =>
        for
          _ <- move(game.kickoff)
          step <- EitherT(ReserveRevisionMessage(op, game.kickoff).plan(c))
          events <- ResolveMatchSummaryMessage(op.write, actor, game.id).planAt(c, step, seed)
          _ <- EitherT(AppendEventsMessage(step, events).plan(c))
        yield ()
      }
      _ <- move(stop)
    yield ()
