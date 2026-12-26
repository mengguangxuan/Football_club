package services.tactics.objects.apiTypes

import cats.data.NonEmptyVector
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.timeline.objects.ReadAt

final case class TranslationResult(at: ReadAt, items: NonEmptyVector[TranslationItem])

object TranslationResult:
  given Encoder[TranslationResult] = deriveEncoder
  given Decoder[TranslationResult] = deriveDecoder
