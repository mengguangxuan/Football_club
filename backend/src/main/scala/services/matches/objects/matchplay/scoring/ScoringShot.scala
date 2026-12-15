package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ScoringShot(shot: Timed[Shot], goal: Timed[Goal])

object ScoringShot:
  given Encoder[ScoringShot] = deriveEncoder
  given Decoder[ScoringShot] = deriveDecoder
