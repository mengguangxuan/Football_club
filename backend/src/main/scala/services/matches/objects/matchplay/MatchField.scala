package services.matches.objects

import services.squad.objects.TeamId
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class MatchField(players: Vector[PlayerPosition], ball: MatchBall, lastPossession: TeamId, regainedAt: Int)

object MatchField:
  given Encoder[MatchField] = deriveEncoder
  given Decoder[MatchField] = deriveDecoder
