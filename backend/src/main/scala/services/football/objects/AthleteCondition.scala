package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class AthleteCondition(fitness: Int, unavailableUntil: Option[java.time.Instant])

object AthleteCondition:
  given Encoder[AthleteCondition] = deriveEncoder
  given Decoder[AthleteCondition] = deriveDecoder
