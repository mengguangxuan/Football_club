package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CoachAppointment(
  coachId: CoachId,
  teamId: TeamId,
  startsAt: java.time.Instant,
  endsAt: Option[java.time.Instant],
  control: CoachControl
)

object CoachAppointment:
  given Encoder[CoachAppointment] = deriveEncoder
  given Decoder[CoachAppointment] = deriveDecoder
