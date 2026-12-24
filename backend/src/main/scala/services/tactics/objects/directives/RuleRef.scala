package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** Local to a team, tactic and version. Index is zero-based inside the entry. */
final case class RuleRef(entryId: CoachTacticId, index: Int)

object RuleRef:
  given Encoder[RuleRef] = deriveEncoder
  given Decoder[RuleRef] = deriveDecoder[RuleRef]
    .validate(TacticDecoding.fields("entryId", "index"), "Unknown reference field")
    .ensure(_.index >= 0, "Negative entry index")
