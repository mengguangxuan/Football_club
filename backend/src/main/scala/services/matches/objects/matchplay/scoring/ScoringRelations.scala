package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ScoringRelations(
  keyPasses: Vector[KeyPass],
  scoringShots: Vector[ScoringShot],
  assists: Vector[Assist]
)

object ScoringRelations:
  given Encoder[ScoringRelations] = deriveEncoder
  given Decoder[ScoringRelations] = deriveDecoder
