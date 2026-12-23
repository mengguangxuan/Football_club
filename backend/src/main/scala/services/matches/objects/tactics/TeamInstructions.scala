package services.matches.objects

import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** Normalized GRF inputs, before role and game-state adjustments.
  * OwnHalf increases towards our goal. SideFocus weights possession history
  * against ball position along the pitch, not the choice of wing.
  */
final case class TeamInstructions(
  defenseWidth: Double, offenseDepth: Double,
  offenseWidth: Double = .74, defenseDepth: Double = .30,
  offenseOwnHalf: Double = .50, defenseOwnHalf: Double = .50,
  offenseMidfieldFocus: Double = .88, defenseMidfieldFocus: Double = .96,
  offenseMidfieldFocusStrength: Double = .50, defenseMidfieldFocusStrength: Double = .50,
  offenseSideFocusStrength: Double = .88, defenseSideFocusStrength: Double = .16,
  offenseMicroFocusStrength: Double = .92, defenseMicroFocusStrength: Double = .96,
  dribbleCenterMagnet: Double = .72, dribbleOffensiveness: Double = .50
):
  private[matches] def values: Vector[Double] = Vector(
    defenseWidth, offenseDepth, offenseWidth, defenseDepth, offenseOwnHalf, defenseOwnHalf,
    offenseMidfieldFocus, defenseMidfieldFocus, offenseMidfieldFocusStrength, defenseMidfieldFocusStrength,
    offenseSideFocusStrength, defenseSideFocusStrength, offenseMicroFocusStrength, defenseMicroFocusStrength,
    dribbleCenterMagnet, dribbleOffensiveness)

  private[matches] def inRange: Boolean = values.forall(x => x >= 0 && x <= 1)

object TeamInstructions:
  val default = TeamInstructions(.70, .34)

  given encoder: Encoder.AsObject[TeamInstructions] = deriveEncoder
  private val fields = encoder.encodeObject(default)
  private val required = Set("defenseWidth", "offenseDepth")
  private val decodeFields = deriveDecoder[TeamInstructions]
    .ensure(_.inRange, "GRF instructions must be between 0 and 1")

  // A saved version is a complete tactic. Omitted optional inputs take the
  // engine defaults, never values from another version or the opposing team.
  given Decoder[TeamInstructions] = Decoder.instance { cursor =>
    cursor.value.asObject match
      case Some(obj) if required.subsetOf(obj.keys.toSet) &&
          obj.toIterable.forall((key, value) => fields.contains(key) && value.isNumber) =>
        decodeFields.decodeJson(Json.fromJsonObject(fields.deepMerge(obj)))
      case _ => Left(io.circe.DecodingFailure("Expected numeric GRF instructions with defenseWidth and offenseDepth", cursor.history))
  }

  // Native acknowledgements must include even the neutral inputs.
  private[matches] val acknowledgement: Decoder[TeamInstructions] =
    decodeFields.validate(c => c.keys.exists(_.toSet == fields.keys.toSet) &&
      fields.keys.forall(k => c.downField(k).focus.exists(_.isNumber)), "Incomplete GRF tactics")
