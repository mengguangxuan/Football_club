package services.career.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CareerState}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.career.utils.WorldRules.requireThat
import services.matches.objects.MatchState
import services.system.api.APIMessage
import services.training.api.CompleteDueTrainingMessage

final case class AdvanceWorldMessage(
  write: WorldWrite,
  target: java.time.Instant
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeEvents(connection, write, request) { state =>
      validateTarget(state) match
        case Left(error) => IO.pure(Left(error))
        case Right(_) =>
          CompleteDueTrainingMessage(state, target).plan(connection).map { completed =>
            val latest = completed.lastOption.map(_.state).getOrElse(state)
            val steps = completed.map(change => change.state -> change.events)
            if latest.at == target then Right(steps)
            else Right(steps :+ (latest.copy(at = target) -> Vector(CareerEvent.CalendarAdvanced)))
          }
    }

  private def validateTarget(state: CareerState): Either[CareerError, Unit] =
    val dueFixture = state.matches.iterator.filter(m => m.state == MatchState.Scheduled && !m.kickoff.isAfter(target))
      .map(_.kickoff).minOption
    for
      _ <- requireThat(target.isAfter(state.at), "Calendar must advance")
      _ <- requireThat(!state.matches.exists(_.state.isInstanceOf[MatchState.Playing]), "Finish the current match first")
      _ <- requireThat(dueFixture.forall(kickoff => !kickoff.isBefore(target)), "Advance up to the next kickoff and resolve that match first")
    yield ()

object AdvanceWorldMessage:
  given Encoder[AdvanceWorldMessage] = deriveEncoder
  given Decoder[AdvanceWorldMessage] = deriveDecoder
