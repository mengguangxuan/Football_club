package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*

enum TacticProposal:
  case Create(id: TacticId, draft: TacticDraft)
  case Revise(id: TacticId, baseVersion: Int, draft: TacticDraft)

object TacticProposal:
  given Encoder[TacticProposal] = deriveEncoder
  given Decoder[TacticProposal] = deriveDecoder[TacticProposal]
    .validate(TacticDecoding.branch("Create" -> Set("id", "draft"),
      "Revise" -> Set("id", "baseVersion", "draft")), "Invalid tactic proposal")
    .ensure({
      case Create(id, _) => id.value.trim.nonEmpty
      case Revise(id, v, _) => id.value.trim.nonEmpty && v > 0 && v < Int.MaxValue
    }, "Invalid tactic ID or base version")
