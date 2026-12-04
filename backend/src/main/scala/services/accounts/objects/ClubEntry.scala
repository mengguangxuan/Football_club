package services.accounts.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.football.objects.BoardAmbition

final case class ClubEntry(id: String, name: String, league: ClubLeague, ambition: BoardAmbition)

object ClubEntry:
  given Encoder[ClubEntry] = deriveEncoder
  given Decoder[ClubEntry] = deriveDecoder
