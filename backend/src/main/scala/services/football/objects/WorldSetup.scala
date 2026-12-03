package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class WorldSetup(
  at: java.time.Instant,
  seed: Long,
  athletes: Vector[Athlete],
  teams: Vector[Team],
  coaches: Vector[Coach],
  squads: Vector[SquadMembership],
  appointments: Vector[CoachAppointment]
)

object WorldSetup:
  given Encoder[WorldSetup] = deriveEncoder
  given Decoder[WorldSetup] = deriveDecoder
