package services.training.objects

import services.athlete.objects.AthleteId
import services.squad.objects.{CoachAppointment, TeamId}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class TrainingSession(
  id: TrainingId,
  teamId: TeamId,
  coach: CoachAppointment,
  startsAt: java.time.Instant,
  endsAt: java.time.Instant,
  content: TrainingContent,
  participants: Set[AthleteId],
  state: TrainingState
)

object TrainingSession:
  given Encoder[TrainingSession] = deriveEncoder
  given Decoder[TrainingSession] = deriveDecoder
