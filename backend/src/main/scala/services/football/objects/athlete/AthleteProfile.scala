package services.football.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class AthleteProfile(
  name: String,
  birthDate: Option[java.time.LocalDate],
  preferredFoot: Option[Foot],
  positions: Vector[PositionProficiency],
  traits: Set[AthleteTrait]
)

object AthleteProfile:
  given Encoder[AthleteProfile] = deriveEncoder
  given Decoder[AthleteProfile] = deriveDecoder
