package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class CardShown(athleteId: AthleteId, color: CardColor)
object CardShown:
  given Encoder[CardShown] = deriveEncoder
  given Decoder[CardShown] = deriveDecoder
