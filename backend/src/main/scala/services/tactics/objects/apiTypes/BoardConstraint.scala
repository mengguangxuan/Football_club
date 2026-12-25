package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.AthleteId

final case class BoardConstraint(limit: RunLimit, sources: Vector[LimitRef], members: Vector[AthleteId], prohibited: Boolean)

object BoardConstraint:
  given Encoder[BoardConstraint] = deriveEncoder
  given Decoder[BoardConstraint] = deriveDecoder[BoardConstraint]
