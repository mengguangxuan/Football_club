package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*

enum PossessionCase:
  case Ours(phase: Option[AttackPhase], holder: OwnHolder)
  case Theirs(phase: Option[DefencePhase], confirmedHolder: Option[Boolean])
  case Disputed
  case Unknown

object PossessionCase:
  given Encoder[PossessionCase] = deriveEncoder
  given Decoder[PossessionCase] = deriveDecoder[PossessionCase]
    .validate(TacticDecoding.branch("Ours" -> Set("phase", "holder"), "Theirs" -> Set("phase", "confirmedHolder"),
      "Disputed" -> Set.empty, "Unknown" -> Set.empty), "Invalid possession")
