package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ByHalf[A](firstHalf: A, secondHalf: A)

object ByHalf:
  given [A: Encoder]: Encoder[ByHalf[A]] = deriveEncoder
  given [A: Decoder]: Decoder[ByHalf[A]] = deriveDecoder
