package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.CoachId

final case class TacticVersionInfo(version: Int, revision: Long, coachId: Option[CoachId])

object TacticVersionInfo:
  given Encoder[TacticVersionInfo] = deriveEncoder
  given Decoder[TacticVersionInfo] = deriveDecoder
