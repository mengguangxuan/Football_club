package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PracticeReplay(frames: Vector[PracticeFrame], decisions: Vector[PracticeDecision], outcome: PracticeOutcome)

object PracticeReplay:
  given Encoder[PracticeReplay] = deriveEncoder
  given Decoder[PracticeReplay] = deriveDecoder
