package services.finance.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.finance.objects.{TransferBudget, TransferPayment}

final case class ClubFinances(seasonStartYear: Int, budgets: Vector[TransferBudget],
    payments: Vector[TransferPayment], salePercent: Int, unpricedFeeEur: Long)

object ClubFinances:
  given Encoder[ClubFinances] = deriveEncoder
  given Decoder[ClubFinances] = deriveDecoder
