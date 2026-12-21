package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.{MatchFrame, MatchId, Timed, TimelineFact}
import services.matches.objects.TimelineFactCodec.given

/** Cumulative legacy replay visible at one world revision. */
final case class ArchivedReplay(revision: Long, matchId: MatchId,
    events: Vector[Timed[TimelineFact]], frames: Vector[MatchFrame])

object ArchivedReplay:
  given Encoder[ArchivedReplay] = deriveEncoder
  given Decoder[ArchivedReplay] = deriveDecoder
