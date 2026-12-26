package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.apiTypes.PracticeReplay

final case class TacticRehearsal(situation: SituationPreview, replay: PracticeReplay)

object TacticRehearsal:
  given Encoder[TacticRehearsal] = deriveEncoder
  given Decoder[TacticRehearsal] = deriveDecoder
