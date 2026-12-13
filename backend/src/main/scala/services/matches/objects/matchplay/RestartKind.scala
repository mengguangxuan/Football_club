package services.matches.objects

import io.circe.{Decoder, Encoder}

enum RestartKind:
  case Kickoff, GoalKick, FreeKick, Corner, ThrowIn, Penalty

object RestartKind:
  given Encoder[RestartKind] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[RestartKind] = Decoder.decodeString.emap { name =>
    RestartKind.values.find(_.productPrefix == name).toRight(s"Unknown RestartKind: $name")
  }
