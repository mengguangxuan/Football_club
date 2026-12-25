package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*

enum TargetAssignment:
  case Executor(rule: RuleRef, candidates: Candidates)
  case Carrier(rule: RuleRef, candidates: Candidates, shortfalls: Vector[Shortfall])
  case RunGroup(limit: LimitRef, candidates: Candidates)

object TargetAssignment:
  given Encoder[TargetAssignment] = deriveEncoder
  given Decoder[TargetAssignment] = deriveDecoder[TargetAssignment]
