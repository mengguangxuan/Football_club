package services.finance.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class ClubAccounts(teamId: TeamId, year: String, source: String, revenueGbp: Long,
    wagesGbp: Long, preTaxGbp: Option[Long], boughtGbp: Long, soldGbp: Long)

object ClubAccounts:
  given Encoder[ClubAccounts] = deriveEncoder
  given Decoder[ClubAccounts] = deriveDecoder
