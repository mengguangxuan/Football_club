package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.MatchId

final case class SharedInterval(matchId: MatchId, enteredMs: Int, leftMs: Int)

object SharedInterval:
  given Encoder[SharedInterval] = deriveEncoder
  given Decoder[SharedInterval] = deriveDecoder
