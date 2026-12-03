package services.football.objects

import io.circe.{Decoder, Encoder}

enum PressingTrigger:
  case OnReception, WideReception, HoldShape

object PressingTrigger:
  def toString(value: PressingTrigger): String = value.productPrefix
  def fromString(value: String): Either[String, PressingTrigger] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown PressingTrigger: $value")

  given Encoder[PressingTrigger] = Encoder.encodeString.contramap(toString)
  given Decoder[PressingTrigger] = Decoder.decodeString.emap(fromString)
