package services.matches.utils.grf.protocol

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

private[matches] final case class GrfSnapshot(version: Int, build: String, key: String, state: String)

private[matches] object GrfSnapshot:
  val version = 10
  given Encoder[GrfSnapshot] = deriveEncoder
  given Decoder[GrfSnapshot] = deriveDecoder[GrfSnapshot].ensure(
    s => s.version == version && s.build.nonEmpty && s.key.nonEmpty && s.state.nonEmpty,
    "Invalid GRF snapshot or unsupported version")
