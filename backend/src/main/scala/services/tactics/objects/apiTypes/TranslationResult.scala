package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.timeline.objects.ReadAt

final case class TranslationResult(at: ReadAt, translation: Translation)

object TranslationResult:
  given Encoder[TranslationResult] = deriveEncoder
  given Decoder[TranslationResult] = deriveDecoder
