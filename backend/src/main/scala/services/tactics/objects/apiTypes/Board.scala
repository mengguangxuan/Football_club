package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.matches.objects.LineupAssignment

final case class Board(draft: TacticDraft, assignments: Vector[LineupAssignment])

object Board:
  given Encoder[Board] = deriveEncoder
  given Decoder[Board] = deriveDecoder[Board]
    .validate(TacticDecoding.fields("draft", "assignments"), "Unexpected board field")
