package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.*

final case class PlayerMovement(
  average: PitchPoint,
  samples: Int,
  running: Option[RunningSamples],
  progressiveCarries: Option[Int]
)

object PlayerMovement:
  given Encoder[PlayerMovement] = deriveEncoder
  given Decoder[PlayerMovement] = deriveDecoder
