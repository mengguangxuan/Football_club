package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Team(id: TeamId, name: String, board: Option[TeamBoard] = None)

object Team:
  given Encoder[Team] = deriveEncoder[Team].mapJsonObject { fields =>
    if fields("board").exists(_.isNull) then fields.remove("board") else fields
  }
  given Decoder[Team] = deriveDecoder
