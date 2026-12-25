package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.matches.objects.LineupAssignment

final case class Candidates(eligible: Vector[LineupAssignment], unavailable: Vector[TargetGap])

object Candidates:
  given Encoder[Candidates] = deriveEncoder
  given Decoder[Candidates] = deriveDecoder[Candidates]
