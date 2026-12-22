package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class TeamShape(
  samples: Int,
  widthMeters: Option[Double],
  depthMeters: Option[Double],
  lineSamples: Int,
  lineHeightMeters: Option[Double]
)

object TeamShape:
  given Encoder[TeamShape] = deriveEncoder
  given Decoder[TeamShape] = deriveDecoder[TeamShape].emap { v =>
    Either.cond(v.samples >= 0 && v.lineSamples >= 0 &&
      List(v.widthMeters, v.depthMeters).forall(n =>
        n.isDefined == (v.samples > 0) && n.forall(x => x.isFinite && x >= 0)) &&
      v.lineHeightMeters.isDefined == (v.lineSamples > 0) && v.lineHeightMeters.forall(_.isFinite), v, "Inconsistent TeamShape")
  }
