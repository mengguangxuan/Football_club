package services.training.objects

import io.circe.{Decoder, Encoder}

enum TacticalExercise:
  case BuildUp, Overlap, CoverTransition

object TacticalExercise:
  def toString(value: TacticalExercise): String = value.productPrefix
  def fromString(value: String): Either[String, TacticalExercise] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown TacticalExercise: $value")

  given Encoder[TacticalExercise] = Encoder.encodeString.contramap(toString)
  given Decoder[TacticalExercise] = Decoder.decodeString.emap(fromString)
