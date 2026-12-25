package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*

enum TargetUse:
  case Executor(rule: RuleRef)
  case Carrier(rule: RuleRef)
  case RunGroup(limit: LimitRef)

object TargetUse:
  given Encoder[TargetUse] = deriveEncoder
  given Decoder[TargetUse] = deriveDecoder[TargetUse]
