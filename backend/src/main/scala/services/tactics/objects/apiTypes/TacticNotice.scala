package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.{AthleteId, Position}
import cats.data.NonEmptyVector

enum TacticNotice:
  case NoMatchingPosition(at: TargetUse, kind: Position)
  case PlayerOutsideSquad(at: TargetUse, id: AthleteId)
  case DuplicateRule(duplicate: RuleRef, retained: RuleRef)
  case CombinedLimits(inputs: NonEmptyVector[LimitRef], effective: RunLimit)

object TacticNotice:
  given Encoder[TacticNotice] = deriveEncoder
  given Decoder[TacticNotice] = deriveDecoder[TacticNotice]
