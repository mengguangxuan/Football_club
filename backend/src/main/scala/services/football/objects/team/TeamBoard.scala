package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class TeamBoard(chairperson: String, ambition: BoardAmbition)

object TeamBoard:
  given Encoder[TeamBoard] = deriveEncoder
  given Decoder[TeamBoard] = deriveDecoder
