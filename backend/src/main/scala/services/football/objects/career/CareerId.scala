package services.football.objects

import io.circe.{Decoder, Encoder}

final case class CareerId(value: String)

object CareerId:
  given Encoder[CareerId] = Encoder.encodeString.contramap(_.value)
  given Decoder[CareerId] = Decoder.decodeString.map(CareerId.apply)
