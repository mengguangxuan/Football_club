package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** GRF user inputs, before the engine applies role and game-state adjustments. */
final case class TeamInstructions(defenseWidth: Double, offenseDepth: Double)

object TeamInstructions:
  val default = TeamInstructions(0.70, 0.34)

  given Encoder[TeamInstructions] = deriveEncoder
  given Decoder[TeamInstructions] = deriveDecoder[TeamInstructions]
    .ensure(i => List(i.defenseWidth, i.offenseDepth).forall(x => x >= 0 && x <= 1),
      "GRF instructions must be between 0 and 1")
    .validate(c => c.keys.exists(_.toSet == Set("defenseWidth", "offenseDepth")) &&
      List("defenseWidth", "offenseDepth").forall(k => c.downField(k).focus.exists(_.isNumber)),
      "Unsupported TeamInstructions fields. Use the current GRF tactic format.")
