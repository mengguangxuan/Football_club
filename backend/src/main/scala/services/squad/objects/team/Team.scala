package services.squad.objects

import services.accounts.objects.ClubLeague
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Team(id: TeamId, name: String, board: Option[TeamBoard] = None,
    marketLeague: Option[ClubLeague] = None)

object Team:
  given Encoder[Team] = deriveEncoder[Team].mapJsonObject { fields =>
    fields.filter((_, value) => !value.isNull)
  }
  given Decoder[Team] = deriveDecoder
