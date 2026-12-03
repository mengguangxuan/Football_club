package services.football.objects

import io.circe.{Decoder, Encoder}

enum BuildUp:
  case Short, Direct, Wide

object BuildUp:
  def toString(value: BuildUp): String = value.productPrefix
  def fromString(value: String): Either[String, BuildUp] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim))
      .toRight(s"Unknown BuildUp: $value")

  given Encoder[BuildUp] = Encoder.encodeString.contramap(toString)
  given Decoder[BuildUp] = Decoder.decodeString.emap(fromString)
