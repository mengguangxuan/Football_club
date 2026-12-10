package services.dressingroom.objects

import io.circe.{Decoder, Encoder}

enum ConversationSpeaker:
  case Coach, Player

object ConversationSpeaker:
  def toString(value: ConversationSpeaker): String = value.productPrefix
  def fromString(value: String): Either[String, ConversationSpeaker] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Unknown speaker: $value")

  given Encoder[ConversationSpeaker] = Encoder.encodeString.contramap(toString)
  given Decoder[ConversationSpeaker] = Decoder.decodeString.emap(fromString)
