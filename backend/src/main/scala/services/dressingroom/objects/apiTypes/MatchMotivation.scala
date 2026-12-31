package services.dressingroom.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

final case class MatchMotivation(athleteId: AthleteId, starts: Int, missed: Int, relationship: Int,
    selection: Int, unanswered: Int, total: Int)

object MatchMotivation:
  given Encoder[MatchMotivation] = deriveEncoder
  given Decoder[MatchMotivation] = deriveDecoder
