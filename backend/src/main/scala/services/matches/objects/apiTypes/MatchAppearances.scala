package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.MatchId

/** One team's registered players for a match, including unused substitutes. */
final case class MatchAppearances(matchId: MatchId, players: Vector[PlayingTime], kickoff: java.time.Instant)

object MatchAppearances:
  given Encoder[MatchAppearances] = deriveEncoder
  given Decoder[MatchAppearances] = deriveDecoder
