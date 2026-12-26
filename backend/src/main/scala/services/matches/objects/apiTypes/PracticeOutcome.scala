package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum PracticeOutcome:
  case Time, Stoppage, Goal

object PracticeOutcome:
  given Encoder[PracticeOutcome] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[PracticeOutcome] = Decoder.decodeString.emap(s =>
    values.find(_.productPrefix == s).toRight(s"Unknown PracticeOutcome: $s"))
