package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class TeamInstructions(buildUp: BuildUp, defence: Defence, transition: TransitionStyle)

object TeamInstructions:
  given Encoder[TeamInstructions] = deriveEncoder
  given Decoder[TeamInstructions] = deriveDecoder
