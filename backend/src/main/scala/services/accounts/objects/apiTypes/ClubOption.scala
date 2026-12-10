package services.accounts.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.accounts.objects.ClubLeague
import services.squad.objects.BoardAmbition

final case class ClubOption(id: String, name: String, league: ClubLeague, ambition: BoardAmbition, available: Boolean)

object ClubOption:
  given Encoder[ClubOption] = deriveEncoder
  given Decoder[ClubOption] = deriveDecoder
