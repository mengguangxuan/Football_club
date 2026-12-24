package services.training.api

import services.tactics.api.GetTacticMessage
import cats.effect.IO
import cats.syntax.all.*
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.training.objects.{TrainingContent, TrainingId}
import services.career.objects.apiTypes.WorldWrite
import services.training.utils.TrainingRules
import cats.data.EitherT
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}
import services.squad.api.GetRegisteredSquadMessage
import services.training.tables.TrainingTable.TrainingTable

final case class ScheduleTrainingMessage(
  write: WorldWrite, actor: String,
  trainingId: TrainingId,
  teamId: TeamId,
  startsAt: java.time.Instant,
  endsAt: java.time.Instant,
  content: TrainingContent,
  participants: Set[AthleteId]
) extends TimelineWrite:
  protected def command = TimelineCommand.ScheduleTraining
  protected def operationKey =
    val canonical = content match
      case TrainingContent.Tactical(_, _, _, slots) =>
        content.asJson.mapObject(_.mapValues(_.mapObject(_.add("slots", slots.toVector.sortBy(_.value).asJson))))
      case _ => content.asJson
    this.asJson.mapObject(_.add("participants", participants.toVector.sortBy(_.value).asJson).add("content", canonical))
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    val at = step.base
    for
      roster <- EitherT(GetRegisteredSquadMessage(at, teamId, at.instant).plan(c))
      starting <- EitherT(GetRegisteredSquadMessage(at, teamId, startsAt).plan(c))
      sessions <- EitherT.liftF(TrainingTable.read(c, at))
      _ <- content match
        case TrainingContent.Tactical(_, tactic, version, slots) =>
          EitherT(GetTacticMessage(at, teamId, tactic, version).plan(c)).flatMap { selected =>
            EitherT.cond[IO](slots.nonEmpty && slots.subsetOf(selected.formation.slots.map(_.id).toSet), (),
              CareerError.InvalidInput("Unknown tactic slots"))
          }
        case TrainingContent.Foundation(_) => EitherT.rightT[IO, CareerError](())
      session <- EitherT.fromEither[IO](TrainingRules.schedule(at.instant, sessions, trainingId, teamId, startsAt,
        endsAt, content, participants, roster, starting))
      _ <- EitherT.liftF(TrainingTable.append(c, step, session))
    yield Vector(CareerEvent.TrainingScheduled(trainingId))

object ScheduleTrainingMessage:
  given Encoder[ScheduleTrainingMessage] = deriveEncoder
  given Decoder[ScheduleTrainingMessage] = deriveDecoder
