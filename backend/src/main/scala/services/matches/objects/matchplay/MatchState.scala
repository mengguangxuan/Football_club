package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum MatchState:
  case Scheduled
  case Playing(detail: DetailedMatch)
  case Finished(result: MatchResult, detail: Option[DetailedMatch])

object MatchState:
  given Encoder[MatchState] = deriveEncoder
  given Decoder[MatchState] = deriveDecoder[MatchState].emap {
    case MatchState.Playing(detail) if detail.phase == ManagerPhase.FullTime =>
      Left("Playing match cannot be at full time")
    case MatchState.Finished(score, Some(detail)) if detail.phase != ManagerPhase.FullTime || detail.score != score =>
      Left("Finished match requires the confirmed full-time score")
    case state => Right(state)
  }
