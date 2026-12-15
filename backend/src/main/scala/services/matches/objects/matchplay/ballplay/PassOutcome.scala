package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

// None means the evidence ends before the pass can be resolved.
final case class PassOutcome(pass: Timed[Pass], end: Option[Timed[PassEnd]])

object PassOutcome:
  given Encoder[PassOutcome] = deriveEncoder
  given Decoder[PassOutcome] = deriveDecoder
