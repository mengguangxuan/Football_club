package services.squad.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

/** Scoped to a squad or a match registration. */
final case class ShirtNumber(athleteId: AthleteId, number: Int, assigned: Boolean)

object ShirtNumber:
  given Encoder[ShirtNumber] = deriveEncoder
  given Decoder[ShirtNumber] = deriveDecoder
