package services.football.objects

import io.circe.{Decoder, Encoder}

enum MatchSimulation:
  case Grf

object MatchSimulation:
  given Encoder[MatchSimulation] = Encoder.encodeString.contramap(_.productPrefix)
  given Decoder[MatchSimulation] = Decoder.decodeString.emap {
    case "Grf" => Right(MatchSimulation.Grf)
    case other => Left(s"Unknown match simulation: $other")
  }
