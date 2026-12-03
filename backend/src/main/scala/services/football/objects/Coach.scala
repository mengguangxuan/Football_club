package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Coach(id: CoachId, name: String)

object Coach:
  given Encoder[Coach] = deriveEncoder
  given Decoder[Coach] = deriveDecoder
