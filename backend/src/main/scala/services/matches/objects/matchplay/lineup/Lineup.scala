package services.matches.objects

import services.athlete.objects.AthleteId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Lineup(starters: Vector[LineupAssignment], substitutes: Vector[AthleteId]):
  def athleteIds: Vector[AthleteId] = starters.map(_.athleteId) ++ substitutes

object Lineup:
  given Encoder[Lineup] = deriveEncoder
  given Decoder[Lineup] = deriveDecoder
