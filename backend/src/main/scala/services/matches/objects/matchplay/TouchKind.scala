package services.matches.objects

import io.circe.{Decoder, Encoder}

enum TouchKind:
  case IntentionalKick, IntentionalNonKick, Accidental, Unknown, Unverified

object TouchKind:
  given Encoder[TouchKind] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[TouchKind] = Decoder.decodeString.emap { name =>
    TouchKind.values.find(_.productPrefix == name).toRight(s"Unknown TouchKind: $name")
  }
