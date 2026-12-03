package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum WorldError:
  case InvalidInput(message: String)
  case InvalidState(message: String)
  case Missing(message: String)
  case Conflict(message: String)

object WorldError:
  given Encoder[WorldError] = deriveEncoder
  given Decoder[WorldError] = deriveDecoder
