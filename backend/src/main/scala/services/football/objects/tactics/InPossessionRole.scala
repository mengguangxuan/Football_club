package services.football.objects

import io.circe.{Decoder, Encoder}

enum InPossessionRole:
  case HoldPosition, OfferSupport, Overlap, RunBehind

object InPossessionRole:
  def toString(value: InPossessionRole): String = value.productPrefix
  def fromString(value: String): Either[String, InPossessionRole] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown InPossessionRole: $value")

  given Encoder[InPossessionRole] = Encoder.encodeString.contramap(toString)
  given Decoder[InPossessionRole] = Decoder.decodeString.emap(fromString)
