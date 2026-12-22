package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

// GRF pitch coordinates in metres from midfield. Home attacks toward positive x.
final case class BallSample(xMeters: Double, yMeters: Double, matchMs: Int, physicsTick: Int)

object BallSample:
  given Encoder[BallSample] = deriveEncoder
  given Decoder[BallSample] = deriveDecoder[BallSample].emap { p =>
    Either.cond(math.abs(p.xMeters) <= 100 && math.abs(p.yMeters) <= 100 &&
      p.matchMs >= 0 && p.matchMs <= 5400000 && p.physicsTick > 0, p, "Invalid GRF ball sample")
  }
