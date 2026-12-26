package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class RehearsalSetup(
    players: Vector[RehearsalSpot], opponents: Vector[RehearsalSpot], opponentHolder: Option[Int],
    seed: Int, useDirectives: Boolean)

object RehearsalSetup:
  given Encoder[RehearsalSetup] = deriveEncoder
  given Decoder[RehearsalSetup] = deriveDecoder
