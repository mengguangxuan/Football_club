package services.dressingroom.objects

import io.circe.{Decoder, Encoder}

enum PublicStatementStance:
  case Criticism, Support, Apology, Explanation, TransferIntent

object PublicStatementStance:
  def toString(value: PublicStatementStance): String = value.productPrefix
  def fromString(value: String): Either[String, PublicStatementStance] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Invalid PublicStatementStance: $value")

  given Encoder[PublicStatementStance] = Encoder.encodeString.contramap(toString)
  given Decoder[PublicStatementStance] = Decoder.decodeString.emap(fromString)
