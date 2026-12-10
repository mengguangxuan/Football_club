package services.training.objects

import io.circe.{Decoder, Encoder}

enum FoundationExercise:
  case Recovery, Conditioning, Technique

object FoundationExercise:
  def toString(value: FoundationExercise): String = value.productPrefix
  def fromString(value: String): Either[String, FoundationExercise] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown FoundationExercise: $value")

  given Encoder[FoundationExercise] = Encoder.encodeString.contramap(toString)
  given Decoder[FoundationExercise] = Decoder.decodeString.emap(fromString)
