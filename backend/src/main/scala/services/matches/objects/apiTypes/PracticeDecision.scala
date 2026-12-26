package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PracticeDecision(ms: Int, player: Int, stage: PracticeStage, action: Option[String])

object PracticeDecision:
  given Encoder[PracticeDecision] = deriveEncoder
  given Decoder[PracticeDecision] = deriveDecoder
