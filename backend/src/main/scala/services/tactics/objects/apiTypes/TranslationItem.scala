package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** One indivisible instruction, including any coupled rules and shared limits. */
final case class TranslationItem(source: String, translation: Translation)

object TranslationItem:
  given Encoder[TranslationItem] = deriveEncoder
  given Decoder[TranslationItem] = deriveDecoder
