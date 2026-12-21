package services.career.objects

import services.competition.objects.CompetitionSeason
import services.matches.objects.Match
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ImportedOpening(
  id: String,
  setup: CareerSetup,
  season: CompetitionSeason,
  fixtures: Vector[Match]
)

object ImportedOpening:
  given Encoder[ImportedOpening] = deriveEncoder
  given Decoder[ImportedOpening] = deriveDecoder
