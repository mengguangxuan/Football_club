package services.training.objects

import io.circe.{Decoder, Encoder}

final case class TrainingId(value: String)

object TrainingId:
  given Encoder[TrainingId] = Encoder.encodeString.contramap(_.value)
  given Decoder[TrainingId] = Decoder.decodeString.map(TrainingId.apply)
