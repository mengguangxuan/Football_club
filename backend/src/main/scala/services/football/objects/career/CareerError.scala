package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum CareerError:
  case InvalidInput(message: String)
  case InvalidState(message: String)
  case Missing(message: String)
  case Conflict(message: String)

object CareerError:
  given Encoder[CareerError] = deriveEncoder
  given Decoder[CareerError] = deriveDecoder
