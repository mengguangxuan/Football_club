package services.athlete.objects.apiTypes

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder
import services.athlete.objects.{AthleteAttributes, AthleteId}

final case class RatingImport(model: String, seasonStart: Int, statsSeason: Int, players: Vector[RatingImport.Player])

object RatingImport:
  enum Source:
    case MatchStats, BodyProfile, Roster

  given Decoder[Source] = Decoder.decodeString.emap { raw =>
    Source.values.find(_.toString == raw).toRight("Unknown initial rating source")
  }

  final case class Player(
    athleteId: AthleteId, name: String, position: String, age: Option[Int],
    source: Source, minutes: Int, competition: Option[Int], attributes: AthleteAttributes
  )

  given Decoder[Player] = deriveDecoder
  given Decoder[RatingImport] = deriveDecoder
