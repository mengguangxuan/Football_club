package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class RunningStats(
  meters: Double,
  excludedJumps: Int,
  belowHighMs: Int,
  highMs: Int,
  sprintMs: Int,
  peakMps: Option[Double],
  highRuns: Int,
  sprints: Int,
  accelerations: Int,
  decelerations: Int
)

object RunningStats:
  given Encoder[RunningStats] = deriveEncoder
  given Decoder[RunningStats] = deriveDecoder[RunningStats].emap { v =>
    Either.cond(v.meters.isFinite && v.meters >= 0 && v.excludedJumps >= 0 &&
      List(v.belowHighMs, v.highMs, v.sprintMs).forall(n => n >= 0 && n % 100 == 0) &&
      v.peakMps.isDefined == (v.belowHighMs.toLong + v.highMs + v.sprintMs > 0) &&
      v.peakMps.forall(s => s >= 0 && s <= 15) &&
      v.highRuns >= 0 && v.sprints >= 0 && v.accelerations >= 0 && v.decelerations >= 0 &&
      v.highRuns * 100L <= v.highMs.toLong + v.sprintMs && v.sprints * 100L <= v.sprintMs, v, "Inconsistent RunningStats")
  }
