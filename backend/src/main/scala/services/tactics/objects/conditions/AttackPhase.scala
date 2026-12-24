package services.tactics.objects

import io.circe.{Decoder, Encoder}

enum AttackPhase:
  case Transition, Settled

object AttackPhase:
  def toString(value: AttackPhase): String = value.productPrefix
  def fromString(value: String): Either[String, AttackPhase] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown AttackPhase: $value")

  given Encoder[AttackPhase] = Encoder.encodeString.contramap(toString)
  given Decoder[AttackPhase] = Decoder.decodeString.emap(fromString)
