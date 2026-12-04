package services.accounts.objects

import io.circe.{Decoder, Encoder}

enum ClubLeague:
  case PremierLeague, LaLiga, SerieA, Bundesliga, Ligue1

object ClubLeague:
  def toString(league: ClubLeague): String = league.productPrefix
  def fromString(value: String): Either[String, ClubLeague] =
    values.find(_.productPrefix.equalsIgnoreCase(value.trim)).toRight(s"Invalid league: $value")

  given Encoder[ClubLeague] = Encoder.encodeString.contramap(toString)
  given Decoder[ClubLeague] = Decoder.decodeString.emap(fromString)
