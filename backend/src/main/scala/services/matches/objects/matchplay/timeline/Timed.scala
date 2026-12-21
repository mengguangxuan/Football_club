package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Timed[+A](clock: MatchClock, fact: A)

object Timed:
  given [A: Encoder]: Encoder[Timed[A]] = deriveEncoder
  given [A: Decoder]: Decoder[Timed[A]] = deriveDecoder
