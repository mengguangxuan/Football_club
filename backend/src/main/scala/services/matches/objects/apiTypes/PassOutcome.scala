package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum PassOutcome:
  case Completed, OpponentControl, SelfRecovery, Out, Offside, Unresolved

object PassOutcome:
  given Encoder[PassOutcome] = Encoder.encodeString.contramap(_.toString)
  given Decoder[PassOutcome] = Decoder.decodeString.emap(value =>
    values.find(_.toString == value).toRight("Unknown PassOutcome"))
