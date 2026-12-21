package services.training.api

import cats.effect.IO
import cats.syntax.all.*
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.training.objects.{TrainingContent, TrainingId}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.training.utils.TrainingRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage

final case class ScheduleTrainingMessage(
  write: WorldWrite,
  trainingId: TrainingId,
  teamId: TeamId,
  startsAt: java.time.Instant,
  endsAt: java.time.Instant,
  content: TrainingContent,
  participants: Set[AthleteId]
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      val current = GetSquadAtMessage(state.squads, state.appointments, state.athletes, teamId, state.at).plan(connection)
      val starting = GetSquadAtMessage(state.squads, state.appointments, state.athletes, teamId, startsAt).plan(connection)
      (current, starting).mapN { (roster, startingRoster) =>
        TrainingRules.schedule(state, trainingId, teamId, startsAt, endsAt, content, participants, roster, startingRoster)
          .map(next => Vector(CareerChange(next, Vector(CareerEvent.TrainingScheduled(trainingId)))))
      }
    }

object ScheduleTrainingMessage:
  given Encoder[ScheduleTrainingMessage] = deriveEncoder
  given Decoder[ScheduleTrainingMessage] = deriveDecoder
