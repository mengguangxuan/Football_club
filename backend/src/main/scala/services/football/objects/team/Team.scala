package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Team(id: TeamId, name: String)

object Team:
  given Encoder[Team] = deriveEncoder
  given Decoder[Team] = deriveDecoder
