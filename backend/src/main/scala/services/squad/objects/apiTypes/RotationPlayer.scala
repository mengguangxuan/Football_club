package services.squad.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.{AthleteCondition, AthleteId}

final case class RotationPlayer(athleteId: AthleteId, available: Boolean, condition: AthleteCondition,
    starts: Int, substituteEntries: Int, unused: Int, notRegistered: Int, missing: Int, outsideSquad: Int,
    playedMs: Long)

object RotationPlayer:
  given Encoder[RotationPlayer] = deriveEncoder
  given Decoder[RotationPlayer] = deriveDecoder
