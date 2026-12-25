package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum BallLane:
  case Left, Centre, Right

object BallLane:
  given Encoder[BallLane] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[BallLane] = Decoder.decodeString.emap(s =>
    values.find(_.productPrefix == s).toRight("Unknown BallLane"))
