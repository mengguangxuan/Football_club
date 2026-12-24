package services.training.objects

import services.tactics.objects.TacticId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

enum TrainingContent:
  case Foundation(exercise: FoundationExercise)
  case Tactical(exercise: TacticalExercise, tacticId: TacticId, version: Int, slots: Set[String])

object TrainingContent:
  given Encoder[TrainingContent] = deriveEncoder
  given Decoder[TrainingContent] = deriveDecoder
