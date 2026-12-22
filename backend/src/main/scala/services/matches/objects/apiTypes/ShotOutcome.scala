package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum ShotOutcome:
  case Goal, Held, Parried, Blocked, OffTarget, Unresolved

object ShotOutcome:
  given Encoder[ShotOutcome] = Encoder.encodeString.contramap(_.toString)
  given Decoder[ShotOutcome] = Decoder.decodeString.emap(value =>
    values.find(_.toString == value).toRight("Unknown ShotOutcome"))
