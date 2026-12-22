package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PlayerSpatialStats(
  samples: Int,
  heat: Vector[Int],
  meanXMeters: Option[Double],
  meanYMeters: Option[Double],
  lastFatigue: Option[Double],
  carryMeters: Double,
  progressiveCarries: Int,
  running: RunningStats
)

object PlayerSpatialStats:
  given Encoder[PlayerSpatialStats] = deriveEncoder
  given Decoder[PlayerSpatialStats] = deriveDecoder[PlayerSpatialStats].emap { v =>
    Either.cond(v.samples >= 0 && v.heat.size == 60 && v.heat.forall(_ >= 0) &&
      v.heat.map(_.toLong).sum == v.samples &&
      List(v.meanXMeters, v.meanYMeters, v.lastFatigue).forall(_.isDefined == (v.samples > 0)) &&
      v.meanXMeters.forall(_.isFinite) && v.meanYMeters.forall(_.isFinite) &&
      v.lastFatigue.forall(f => f >= 0 && f <= 1) &&
      v.carryMeters >= 0 && v.carryMeters <= v.running.meters && v.progressiveCarries >= 0 &&
      v.running.meters <= v.samples * 0.15 &&
      v.running.belowHighMs.toLong + v.running.highMs + v.running.sprintMs <= 10L * v.samples, v, "Inconsistent PlayerSpatialStats")
  }
