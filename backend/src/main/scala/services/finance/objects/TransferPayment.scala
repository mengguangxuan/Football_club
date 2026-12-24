package services.finance.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import java.time.Instant

final case class TransferPayment(revision: Long, instant: Instant, athleteId: AthleteId,
    seller: TeamId, buyer: TeamId, feeEur: Long, creditedEur: Long)

object TransferPayment:
  given Encoder[TransferPayment] = deriveEncoder
  given Decoder[TransferPayment] = deriveDecoder
