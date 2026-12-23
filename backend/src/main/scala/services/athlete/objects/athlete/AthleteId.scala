package services.athlete.objects

import cats.kernel.Order
import io.circe.{Decoder, Encoder}

final case class AthleteId(value: String)

object AthleteId:
  given Order[AthleteId] = Order.by(_.value)
  given Encoder[AthleteId] = Encoder.encodeString.contramap(_.value)
  given Decoder[AthleteId] = Decoder.decodeString.map(AthleteId.apply)
