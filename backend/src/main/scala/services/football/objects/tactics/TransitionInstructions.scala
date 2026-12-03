package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class TransitionInstructions(onRegain: OnRegain, onLoss: OnLoss)

object TransitionInstructions:
  given Encoder[TransitionInstructions] = deriveEncoder
  given Decoder[TransitionInstructions] = deriveDecoder
