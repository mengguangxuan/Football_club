package services.dressingroom.objects

import io.circe.{Decoder, Encoder}

enum PublicStatementChannel:
  case PressConference, MediaInterview, SocialMedia, ClubStatement

object PublicStatementChannel:
  def toString(value: PublicStatementChannel): String = value.productPrefix
  def fromString(value: String): Either[String, PublicStatementChannel] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Invalid PublicStatementChannel: $value")

  given Encoder[PublicStatementChannel] = Encoder.encodeString.contramap(toString)
  given Decoder[PublicStatementChannel] = Decoder.decodeString.emap(fromString)
