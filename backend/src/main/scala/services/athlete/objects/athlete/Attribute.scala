package services.athlete.objects

import io.circe.{Decoder, Encoder}

/** A reference to one of the 22 base values recorded for an athlete. */
enum Attribute(val read: AthleteAttributes => Float):
  case Balance extends Attribute(_.physicalBalance)
  case Reaction extends Attribute(_.physicalReaction)
  case Acceleration extends Attribute(_.physicalAcceleration)
  case Velocity extends Attribute(_.physicalVelocity)
  case Stamina extends Attribute(_.physicalStamina)
  case Agility extends Attribute(_.physicalAgility)
  case ShotPower extends Attribute(_.physicalShotPower)
  case StandingTackle extends Attribute(_.technicalStandingTackle)
  case SlidingTackle extends Attribute(_.technicalSlidingTackle)
  case BallControl extends Attribute(_.technicalBallControl)
  case Dribbling extends Attribute(_.technicalDribble)
  case ShortPass extends Attribute(_.technicalShortPass)
  case HighPass extends Attribute(_.technicalHighPass)
  case Header extends Attribute(_.technicalHeader)
  case Shot extends Attribute(_.technicalShot)
  case Volley extends Attribute(_.technicalVolley)
  case Calmness extends Attribute(_.mentalCalmness)
  case WorkRate extends Attribute(_.mentalWorkRate)
  case Resilience extends Attribute(_.mentalResilience)
  case DefensivePositioning extends Attribute(_.mentalDefensivePositioning)
  case OffensivePositioning extends Attribute(_.mentalOffensivePositioning)
  case Vision extends Attribute(_.mentalVision)

object Attribute:
  def toString(value: Attribute): String = value.productPrefix
  def fromString(value: String): Either[String, Attribute] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown Attribute: $value")

  given Encoder[Attribute] = Encoder.encodeString.contramap(toString)
  given Decoder[Attribute] = Decoder.decodeString.emap(fromString)
