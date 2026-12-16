package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class RunningSamples(
  metres: Double,
  highIntensityRuns: Int,
  sprintsFirstHalf: Int,
  sprintsSecondHalf: Int,
  accelerations: Int,
  decelerations: Int
)

object RunningSamples:
  given Encoder[RunningSamples] = deriveEncoder
  given Decoder[RunningSamples] = deriveDecoder
