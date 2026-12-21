package services.dressingroom.objects

import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class AthleteAction(
  athleteId: AthleteId,
  teamId: TeamId,
  occurredAt: java.time.Instant,
  kind: AthleteActionKind,
  relatedTo: Option[RelationshipPerson]
)

object AthleteAction:
  given Encoder[AthleteAction] = deriveEncoder
  given Decoder[AthleteAction] = deriveDecoder
