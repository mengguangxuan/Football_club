package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchReport(players: Vector[MatchPlayerAnalysis], possession: Vector[TeamPossessionStats])

object MatchReport:
  given Encoder[MatchReport] = deriveEncoder
  given Decoder[MatchReport] = deriveDecoder
