package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.tactics.objects.{FormationPoint, Instruction, RuleRef}

final case class RehearsalPath(
    player: AthleteId, instruction: Instruction, sources: Vector[RuleRef],
    start: FormationPoint, via: FormationPoint, end: FormationPoint, startMs: Int, endMs: Int)

object RehearsalPath:
  given Encoder[RehearsalPath] = deriveEncoder
  given Decoder[RehearsalPath] = deriveDecoder
