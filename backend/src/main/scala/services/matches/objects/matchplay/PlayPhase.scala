package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum PlayPhase:
  case OpenPlay, Stopped
  case Preparing(kind: RestartKind)

object PlayPhase:
  given Encoder[PlayPhase] = deriveEncoder
  given Decoder[PlayPhase] = deriveDecoder
