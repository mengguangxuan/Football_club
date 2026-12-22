package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PossessionPhase(
  start: BallSample, finish: BallSample, fromTurnover: Boolean,
  shots: Int, goal: Boolean, counterAttack: Boolean
)

object PossessionPhase:
  given Encoder[PossessionPhase] = deriveEncoder
  given Decoder[PossessionPhase] = deriveDecoder[PossessionPhase].emap { phase =>
    Either.cond(phase.start.physicsTick <= phase.finish.physicsTick &&
      phase.start.matchMs <= phase.finish.matchMs && phase.shots >= 0 &&
      (!phase.counterAttack || phase.fromTurnover), phase, "Invalid possession phase")
  }
