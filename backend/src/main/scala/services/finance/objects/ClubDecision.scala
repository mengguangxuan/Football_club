package services.finance.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

enum ClubDecision:
  case Budget(revision: Long, teamId: TeamId, requestedEur: Long, grantedEur: Long,
    conditional: Boolean, reason: String, reply: String, ai: Boolean)
  case Transfer(revision: Long, buyer: TeamId, seller: TeamId, athleteId: AthleteId,
    offerEur: Option[Long], status: NegotiationStatus, priceEur: Long, reason: String, reply: String, ai: Boolean)

object ClubDecision:
  given Encoder[ClubDecision] = deriveEncoder
  given Decoder[ClubDecision] = deriveDecoder
