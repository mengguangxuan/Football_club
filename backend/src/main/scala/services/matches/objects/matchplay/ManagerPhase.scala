package services.matches.objects

import io.circe.{Decoder, Encoder}

enum ManagerPhase(val wire: String):
  case PreMatch extends ManagerPhase("PreMatch")
  case FirstHalf extends ManagerPhase("1stHalf")
  case HalfTime extends ManagerPhase("HalfTime")
  case SecondHalf extends ManagerPhase("2ndHalf")
  case FullTime extends ManagerPhase("FullTime")

object ManagerPhase:
  given Encoder[ManagerPhase] = Encoder.encodeString.contramap(_.wire)
  given Decoder[ManagerPhase] = Decoder.decodeString.emap(name =>
    values.find(_.wire == name).toRight("Unknown GRF phase"))
