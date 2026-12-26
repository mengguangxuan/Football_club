package services.squad.objects

import services.athlete.objects.AthleteId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class SquadMembership(
  athleteId: AthleteId,
  teamId: TeamId,
  startsAt: java.time.Instant,
  endsAt: Option[java.time.Instant],
  assignedNumber: Option[Int] = None
)

object SquadMembership:
  given Encoder[SquadMembership] = deriveEncoder
  given Decoder[SquadMembership] = deriveDecoder
