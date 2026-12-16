package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class KeeperDistribution(
  attempts: Int,
  completed: Int,
  shotSequences: Option[Int]
)

object KeeperDistribution:
  given Encoder[KeeperDistribution] = deriveEncoder
  given Decoder[KeeperDistribution] = deriveDecoder
