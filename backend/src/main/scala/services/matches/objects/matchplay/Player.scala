package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.squad.objects.{AthleteId, TeamId}

/** One registered athlete at the current clock of a detailed match. */
final case class Player(
  matchId: MatchId,
  teamId: TeamId,
  athleteId: AthleteId,
  started: Boolean,
  playedSeconds: Int,
  status: LineupStatus
)

object Player:
  given Encoder[Player] = deriveEncoder
  given Decoder[Player] = deriveDecoder
