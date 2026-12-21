package services.career.api

import cats.effect.IO
import cats.data.EitherT
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.career.utils.WorldRules.requireThat
import services.matches.api.{HasPlayingMatchMessage, GetNextKickoffMessage}
import services.timeline.objects.ReadAt
import services.system.api.APIMessage
import services.training.api.CompleteDueTrainingMessage

final case class AdvanceWorldMessage(
  write: WorldWrite,
  target: java.time.Instant
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      val at = ReadAt(write.worldId, write.expectedRevision, state.at)
      (for
        _ <- EitherT.fromEither[IO](requireThat(target.isAfter(state.at), "Calendar must advance"))
        playing <- EitherT.liftF(HasPlayingMatchMessage(at).plan(connection))
        _ <- EitherT.fromEither[IO](requireThat(!playing, "Finish the current match first"))
        due <- EitherT.liftF(GetNextKickoffMessage(at, target).plan(connection))
        _ <- EitherT.fromEither[IO](requireThat(due.forall(kickoff => !kickoff.isBefore(target)),
          "Advance up to the next kickoff and resolve that match first"))
        completed <- EitherT.liftF(CompleteDueTrainingMessage(state, target).plan(connection))
      yield
        val latest = completed.lastOption.map(_.state).getOrElse(state)
        if latest.at == target then completed
        else completed :+ CareerChange(latest.copy(at = target), Vector(CareerEvent.CalendarAdvanced))
      ).value
    }

object AdvanceWorldMessage:
  given Encoder[AdvanceWorldMessage] = deriveEncoder
  given Decoder[AdvanceWorldMessage] = deriveDecoder
