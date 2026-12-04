package services.football.objects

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
