package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.AthleteId

final case class ActionPreference(player: AthleteId, action: String, tendency: Option[Tendency],
  effective: Vector[RuleRef], overridden: Vector[RuleRef], uncertain: Vector[RuleRef])

object ActionPreference:
  given Encoder[ActionPreference] = deriveEncoder
  given Decoder[ActionPreference] = deriveDecoder[ActionPreference]
