package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}

enum TurnoverCause:
  case Interception, FailedPass, Tackle, Clearance, Unknown

object TurnoverCause:
  given Encoder[TurnoverCause] = Encoder.encodeString.contramap(_.toString)
  given Decoder[TurnoverCause] = Decoder.decodeString.emap(value =>
    values.find(_.toString == value).toRight("Unknown TurnoverCause"))
