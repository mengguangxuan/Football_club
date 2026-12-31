package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant
import services.athlete.objects.AthleteId
import services.matches.objects.MatchId
import services.squad.objects.TeamId

/** None means summary only. Some(empty) is a known lineup without the requested players. */
final case class AppearanceGame(matchId: MatchId, kickoff: Instant, opponent: TeamId,
    members: Set[AthleteId], players: Option[Vector[Player]])

object AppearanceGame:
  given Encoder[AppearanceGame] = deriveEncoder
  given Decoder[AppearanceGame] = deriveDecoder
