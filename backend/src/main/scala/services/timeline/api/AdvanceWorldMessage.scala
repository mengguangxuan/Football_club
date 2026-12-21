package services.timeline.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.syntax.*
import java.sql.Connection
import java.time.Instant
import services.career.api.GetCareerMessage
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.matches.api.{GetNextKickoffMessage, HasPlayingMatchMessage}
import services.system.api.APIMessage
import services.timeline.objects.{Operation, TimelineCommand}

/** Versioned store only. Training is not yet registered in this calendar. */
final case class AdvanceWorldMessage(write: WorldWrite, actor: String, target: Instant)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    (for
      _ <- EitherT(GetCareerMessage(write.worldId, actor).plan(connection))
      operation <- EitherT(BeginOperationMessage(write, actor, TimelineCommand.AdvanceWorld, target.asJson).plan(connection))
      receipt <- operation match
        case Operation.Replay(previous) => EitherT.rightT[IO, CareerError](previous)
        case op: Operation.Pending => advance(connection, op)
    yield receipt).value

  private def advance(c: Connection, op: Operation.Pending): EitherT[IO, CareerError, WorldUpdate] =
    val at = op.base
    for
      _ <- EitherT.cond[IO](target.isAfter(at.instant), (), CareerError.InvalidInput("Time must advance"))
      playing <- EitherT.liftF(HasPlayingMatchMessage(at).plan(c))
      _ <- EitherT.cond[IO](!playing, (), CareerError.InvalidState("Finish the current match first"))
      next <- EitherT.liftF(GetNextKickoffMessage(at, target).plan(c))
      _ <- EitherT.cond[IO](!next.exists(_.isBefore(target)), (), CareerError.InvalidState("Cannot pass an unresolved kickoff"))
      step <- EitherT(ReserveRevisionMessage(op, target).plan(c))
      _ <- EitherT(AppendEventsMessage(step, Vector(CareerEvent.CalendarAdvanced)).plan(c))
      receipt <- EitherT(FinishOperationMessage(op).plan(c))
    yield receipt
