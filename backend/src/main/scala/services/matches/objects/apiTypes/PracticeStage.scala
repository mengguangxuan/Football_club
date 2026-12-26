package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum PracticeStage:
  case Started, PassTouch, ShotOrClearance, PassScore, PassThreshold

object PracticeStage:
  given Encoder[PracticeStage] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[PracticeStage] = Decoder.decodeString.emap(s =>
    values.find(_.productPrefix == s).toRight(s"Unknown PracticeStage: $s"))
