package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.timeline.objects.ReadAt

final case class TacticPreview(at: ReadAt, review: TacticReview)

object TacticPreview:
  given Encoder[TacticPreview] = deriveEncoder
  given Decoder[TacticPreview] = deriveDecoder[TacticPreview]
