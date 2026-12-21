package services.athlete.objects

import io.circe.{Decoder, DecodingFailure, Encoder, JsonObject}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** Frozen PlayerData base values. Match difficulty and fatigue are applied by GRF. */
final case class AthleteAttributes(
  physicalBalance: Float,
  physicalReaction: Float,
  physicalAcceleration: Float,
  physicalVelocity: Float,
  physicalStamina: Float,
  physicalAgility: Float,
  physicalShotPower: Float,
  technicalStandingTackle: Float,
  technicalSlidingTackle: Float,
  technicalBallControl: Float,
  technicalDribble: Float,
  technicalShortPass: Float,
  technicalHighPass: Float,
  technicalHeader: Float,
  technicalShot: Float,
  technicalVolley: Float,
  mentalCalmness: Float,
  mentalWorkRate: Float,
  mentalResilience: Float,
  mentalDefensivePositioning: Float,
  mentalOffensivePositioning: Float,
  mentalVision: Float
)

object AthleteAttributes:
  private val names = Map(
    "physicalBalance" -> "physical_balance",
    "physicalReaction" -> "physical_reaction",
    "physicalAcceleration" -> "physical_acceleration",
    "physicalVelocity" -> "physical_velocity",
    "physicalStamina" -> "physical_stamina",
    "physicalAgility" -> "physical_agility",
    "physicalShotPower" -> "physical_shotpower",
    "technicalStandingTackle" -> "technical_standingtackle",
    "technicalSlidingTackle" -> "technical_slidingtackle",
    "technicalBallControl" -> "technical_ballcontrol",
    "technicalDribble" -> "technical_dribble",
    "technicalShortPass" -> "technical_shortpass",
    "technicalHighPass" -> "technical_highpass",
    "technicalHeader" -> "technical_header",
    "technicalShot" -> "technical_shot",
    "technicalVolley" -> "technical_volley",
    "mentalCalmness" -> "mental_calmness",
    "mentalWorkRate" -> "mental_workrate",
    "mentalResilience" -> "mental_resilience",
    "mentalDefensivePositioning" -> "mental_defensivepositioning",
    "mentalOffensivePositioning" -> "mental_offensivepositioning",
    "mentalVision" -> "mental_vision"
  )
  private val wire = names.map(_.swap)
  private val read = deriveDecoder[AthleteAttributes]

  def valid(values: AthleteAttributes): Boolean =
    values.productIterator.forall {
      case v: Float => v.isFinite && v >= 0.01f && v <= 1f
      case _ => false
    }

  given Encoder[AthleteAttributes] = deriveEncoder[AthleteAttributes].mapJsonObject { obj =>
    JsonObject.fromIterable(obj.toIterable.map((name, v) => names(name) -> v))
  }

  given Decoder[AthleteAttributes] = Decoder.instance { cursor =>
    val error = DecodingFailure("Expected 22 GRF attributes in [0.01,1]. Use a grf22 opening.", cursor.history)
    cursor.value.asObject.filter(_.keys.toSet == wire.keySet).toRight(error).flatMap { obj =>
      val fields = obj.toIterable.map((key, v) => wire(key) -> v)
      read.decodeJson(JsonObject.fromIterable(fields).toJson).filterOrElse(valid, error)
    }
  }
