package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** Baseline on the coach's board in team-relative coordinates, both axes 0–100. */
final case class FormationPoint(x: Double, y: Double)

object FormationPoint:
  given Encoder[FormationPoint] = deriveEncoder
  given Decoder[FormationPoint] = deriveDecoder
