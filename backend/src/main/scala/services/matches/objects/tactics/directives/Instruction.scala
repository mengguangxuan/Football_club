package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** The branch fixes who controls the ball, so incompatible phase filters cannot be mixed. */
enum Instruction:
  case WithBall(action: BallAction, phase: Option[AttackPhase] = None)
  case Support(action: SupportAction, when: SupportWhen = SupportWhen())
  case Defend(action: DefenceAction, when: DefenceWhen = DefenceWhen())

object Instruction:
  given Encoder[Instruction] = deriveEncoder
  given Decoder[Instruction] = deriveDecoder[Instruction]
    .validate(TacticDecoding.branch(
      "WithBall" -> Set("action", "phase"),
      "Support" -> Set("action", "when"),
      "Defend" -> Set("action", "when")
    ), "Expected one instruction with fields for its possession context")
