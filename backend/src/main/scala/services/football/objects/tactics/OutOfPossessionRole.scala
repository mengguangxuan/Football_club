package services.football.objects

import io.circe.{Decoder, Encoder}

enum OutOfPossessionRole:
  case MaintainShape, Press, Cover

object OutOfPossessionRole:
  def toString(value: OutOfPossessionRole): String = value.productPrefix
  def fromString(value: String): Either[String, OutOfPossessionRole] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown OutOfPossessionRole: $value")

  given Encoder[OutOfPossessionRole] = Encoder.encodeString.contramap(toString)
  given Decoder[OutOfPossessionRole] = Decoder.decodeString.emap(fromString)
