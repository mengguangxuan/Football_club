package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.ManagerPhase

enum PlanUsage:
  case NoDetail
  case Registered(tactic: TacticVersionRef)
  case Played(phase: ManagerPhase, intervals: Vector[PlanInterval], pending: Option[TacticVersionRef])

object PlanUsage:
  given Encoder[PlanUsage] = deriveEncoder
  given Decoder[PlanUsage] = deriveDecoder
