package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant

final case class StartCommitment(minimumStarts: Int, through: Instant)

object StartCommitment:
  given Encoder[StartCommitment] = deriveEncoder
  given Decoder[StartCommitment] = deriveDecoder
