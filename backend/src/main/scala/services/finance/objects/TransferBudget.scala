package services.finance.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.TeamId

final case class TransferBudget(teamId: TeamId, accounts: Option[ClubAccounts], annualEur: Long,
    summerNetEur: Long, supportEur: Long, emergencyEur: Long, spentEur: Long, returnedEur: Long,
    availableEur: Long, extraEur: Long = 0L)

object TransferBudget:
  given Encoder[TransferBudget] = deriveEncoder
  given Decoder[TransferBudget] = deriveDecoder
