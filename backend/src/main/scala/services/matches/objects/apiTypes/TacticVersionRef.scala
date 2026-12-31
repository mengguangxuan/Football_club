package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.TacticId

final case class TacticVersionRef(tacticId: TacticId, version: Int)

object TacticVersionRef:
  given Encoder[TacticVersionRef] = deriveEncoder
  given Decoder[TacticVersionRef] = deriveDecoder
