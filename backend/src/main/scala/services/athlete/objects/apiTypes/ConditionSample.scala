package services.athlete.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant
import services.athlete.objects.{AthleteCondition, AthleteId}

final case class ConditionSample(athleteId: AthleteId, revision: Long, instant: Instant, condition: AthleteCondition)

object ConditionSample:
  given Encoder[ConditionSample] = deriveEncoder
  given Decoder[ConditionSample] = deriveDecoder
