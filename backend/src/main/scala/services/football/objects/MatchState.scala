package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum MatchState:
  case Scheduled
  case Playing(detail: DetailedMatch)
  case Finished(result: MatchResult, detail: Option[DetailedMatch])

object MatchState:
  given Encoder[MatchState] = deriveEncoder
  given Decoder[MatchState] = deriveDecoder
