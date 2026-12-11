package services.accounts.objects

import services.squad.objects.BoardAmbition
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class ClubEntry(id: String, name: String, league: ClubLeague, ambition: BoardAmbition)

object ClubEntry:
  given Encoder.AsObject[ClubEntry] = deriveEncoder
  given Decoder[ClubEntry] = deriveDecoder
