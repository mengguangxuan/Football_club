package services.career.objects

import services.athlete.objects.Athlete
import services.squad.objects.{Coach, CoachAppointment, SquadMembership, Team}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class CareerSetup(
  at: java.time.Instant,
  seed: Long,
  athletes: Vector[Athlete],
  teams: Vector[Team],
  coaches: Vector[Coach],
  squads: Vector[SquadMembership],
  appointments: Vector[CoachAppointment]
)

object CareerSetup:
  given Encoder[CareerSetup] = deriveEncoder
  given Decoder[CareerSetup] = deriveDecoder
