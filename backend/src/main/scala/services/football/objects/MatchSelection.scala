package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchSelection(tacticId: TacticId, tacticVersion: Int, lineup: Lineup)

object MatchSelection:
  given Encoder[MatchSelection] = deriveEncoder
  given Decoder[MatchSelection] = deriveDecoder
