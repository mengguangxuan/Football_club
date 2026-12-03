package services.football.objects

import io.circe.{Decoder, Encoder}

enum CommitmentStatus:
  case Pending, Fulfilled, Expired

object CommitmentStatus:
  def toString(value: CommitmentStatus): String = value.productPrefix
  def fromString(value: String): Either[String, CommitmentStatus] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Unknown commitment status: $value")

  given Encoder[CommitmentStatus] = Encoder.encodeString.contramap(toString)
  given Decoder[CommitmentStatus] = Decoder.decodeString.emap(fromString)
