package services.training.objects

import services.athlete.objects.AthleteId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class TrainingEffect(athleteId: AthleteId, fitnessBefore: Int, fitnessAfter: Int, leftEarly: Option[Boolean] = None)

object TrainingEffect:
  given Encoder[TrainingEffect] = deriveEncoder
  given Decoder[TrainingEffect] = deriveDecoder
