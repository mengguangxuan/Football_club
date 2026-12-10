package services.training.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum TrainingState:
  case Scheduled
  case Completed(effects: Vector[TrainingEffect])

object TrainingState:
  given Encoder[TrainingState] = deriveEncoder
  given Decoder[TrainingState] = deriveDecoder
